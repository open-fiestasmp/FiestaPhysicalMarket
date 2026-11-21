import com.fiesta.auction.*;
import com.google.gson.Gson;
import java.nio.file.*;
import java.io.IOException;
import java.util.*;
public class MarketRecoveryTest {
 static final String PLAYER="954b157e-fc43-4d8d-9096-bb6bb96680fa";
 static class Inv implements TransactionCoordinator.Inventory {
  byte[] now="emeralds-before".getBytes();
  public byte[] snapshot(){return now.clone();}
  public void applyAndSave(byte[] b){now=b.clone();}
 }
 public static void main(String[] args)throws Exception{
  Path root=Files.createTempDirectory("fiesta-market-recovery");AuctionLedger db=new AuctionLedger(root.resolve("ledger.json"));
  AuctionLedger.Listing listing=db.create("house","seller","item",100,"fixed",0);
  InventoryJournal j=new InventoryJournal(root.resolve("journal"));MarketDispatcher dispatcher=new MarketDispatcher(db);
  MarketDispatcher.Payload payload=new MarketDispatcher.Payload();payload.listing=listing.id;
  Inv inventory=new Inv();byte[] after="emeralds-after".getBytes();
  InventoryJournal.Intent intent=j.prepare(PLAYER,"buy",new Gson().toJson(payload),inventory.snapshot(),after);
  try{new TransactionCoordinator(j,dispatcher).execute("309a060e-a4bc-4eb7-9def-642c1d7832fe","buy","{}",after,new Inv());throw new AssertionError("market accepted a trade during pending recovery");}catch(IOException expected){}
  inventory.applyAndSave(after);dispatcher.apply(intent); // crash after durable ledger commit, before clearing journal
  AuctionLedger reopened=new AuctionLedger(root.resolve("ledger.json"));InventoryJournal reopenedJournal=new InventoryJournal(root.resolve("journal"));
  TransactionCoordinator recovery=new TransactionCoordinator(reopenedJournal,new MarketDispatcher(reopened));
  if(recovery.recover(PLAYER,inventory)!=InventoryJournal.Recovery.AFTER)throw new AssertionError("failed recovery");
  if(reopened.claims(PLAYER).size()!=1||reopened.claims("seller").size()!=1||reopened.claims("house").size()!=1)throw new AssertionError("duplicate or missing claims");
  if(reopenedJournal.pending(PLAYER)!=null)throw new AssertionError("intent not cleared");
  System.out.println("End-to-end ledger recovery test passed: purchase commit replay does not duplicate claims.");
 }
}
