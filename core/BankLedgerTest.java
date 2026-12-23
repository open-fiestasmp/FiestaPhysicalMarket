import com.fiesta.auction.AuctionLedger;
import com.fiesta.auction.InventoryJournal;
import com.fiesta.auction.MarketDispatcher;
import com.google.gson.Gson;
import java.nio.file.Files;
import java.nio.file.attribute.FileTime;
import java.util.UUID;

public final class BankLedgerTest {
 private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
 private static String uuid(){return UUID.randomUUID().toString();}
 private static InventoryJournal.Intent intent(String id,String player,String operation,MarketDispatcher.Payload payload){
  InventoryJournal.Intent result=new InventoryJournal.Intent();result.id=id;result.player=player;result.operation=operation;result.payload=new Gson().toJson(payload);return result;
 }
 public static void main(String[] args)throws Exception{
  String owner=uuid(),buyer=uuid(),other=uuid();long period=30L*24_000L,firstTime=500L;
  java.nio.file.Path ledgerFile=Files.createTempDirectory("fiesta-bank-ledger").resolve("ledger.json");
  AuctionLedger ledger=new AuctionLedger(ledgerFile);
  ledger.initializeBankFeeSchedule(firstTime,period);
  check(ledger.nextBankFeeWorldTime()==firstTime+period,"first fee is scheduled one Minecraft month later");
  ledger.bankDeposit(buyer,100_000L,"deposit-1");ledger.bankDeposit(buyer,100_000L,"deposit-1");
  check(ledger.bankBalanceMilli(buyer)==100_000L,"deposit replay is idempotent");
  FileTime unchanged=FileTime.fromMillis(1_000_000_000L);
  Files.setLastModifiedTime(ledgerFile,unchanged);
  for(int i=0;i<100;i++)check(ledger.settleBankFees(firstTime+period-1,period,1,owner).periods==0,"fee does not run early");
  check(Files.getLastModifiedTime(ledgerFile).equals(unchanged),"idle fee checks must not rewrite the ledger");
  AuctionLedger.BankFeeSettlement first=ledger.settleBankFees(firstTime+period,period,1,owner);
  check(first.periods==1&&ledger.bankBalanceMilli(buyer)==99_000L,"one percent fee on first due world tick");
  check(ledger.bankBalanceMilli(owner)==1_000L&&first.feesMilli.get(buyer)==1_000L,"fee credited to owner account");
  check(ledger.settleBankFees(firstTime+period,period,1,owner).periods==0,"same world tick cannot charge twice");
  AuctionLedger.BankFeeSettlement second=ledger.settleBankFees(firstTime+2*period,period,1,owner);
  check(second.periods==1&&ledger.bankBalanceMilli(buyer)==98_010L,"fee compounds after a second Minecraft month");
  check(ledger.bankBalanceMilli(owner)==1_990L,"owner balance is assessed and its fee returns to the configured fee account");
  check(second.feesMilli.get(buyer)==990L&&second.feesMilli.get(owner)==10L,"monthly fee amounts are tracked per account");
  AuctionLedger reloaded=new AuctionLedger(ledgerFile);
  check(reloaded.bankBalanceMilli(buyer)==98_010L&&reloaded.nextBankFeeWorldTime()==firstTime+3*period,"bank state and next due time survive reload");

  AuctionLedger fractional=new AuctionLedger(Files.createTempDirectory("fiesta-bank-fraction").resolve("ledger.json"));
  fractional.initializeBankFeeSchedule(0,period);fractional.bankDeposit(other,1L,"one-milli");
  AuctionLedger.BankFeeSettlement fraction=fractional.settleBankFees(100L*period,period,1,owner);
  check(fraction.periods==100&&fraction.feesMilli.get(other)==1L&&fractional.bankBalanceMilli(other)==0,"sub-milli fee remainder carries across Minecraft months");

  AuctionLedger purchases=new AuctionLedger(Files.createTempDirectory("fiesta-bank-shop").resolve("ledger.json"));
  MarketDispatcher dispatcher=new MarketDispatcher(purchases);
  MarketDispatcher.Payload deposit=new MarketDispatcher.Payload();deposit.amountMilli=20_000L;
  InventoryJournal.Intent depositIntent=intent("journal-deposit",buyer,"bank-deposit",deposit);dispatcher.apply(depositIntent);dispatcher.apply(depositIntent);
  MarketDispatcher.Payload buy=new MarketDispatcher.Payload();buy.priceMilli=10_000L;buy.feeMilli=2_000L;buy.feeRecipient=owner;
  InventoryJournal.Intent buyIntent=intent("journal-shop-buy",buyer,"shop-buy",buy);dispatcher.apply(buyIntent);dispatcher.apply(buyIntent);
  check(purchases.bankBalanceMilli(buyer)==8_000L&&purchases.bankBalanceMilli(owner)==2_000L,"shop purchase debits base price plus fee exactly once");
  MarketDispatcher.Payload withdraw=new MarketDispatcher.Payload();withdraw.amountMilli=1_000L;
  InventoryJournal.Intent withdrawIntent=intent("journal-withdraw",owner,"bank-withdraw",withdraw);dispatcher.apply(withdrawIntent);dispatcher.apply(withdrawIntent);
  check(purchases.bankBalanceMilli(owner)==1_000L,"withdrawal replay is idempotent");
  System.out.println("Bank ledger tests passed: world-time fees, fractional carry, persistence, shop surcharge, and replay safety.");
 }
}
