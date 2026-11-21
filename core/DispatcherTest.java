import com.fiesta.auction.*;
import com.google.gson.Gson;
import java.nio.file.*;
public class DispatcherTest {
 static InventoryJournal.Intent intent(String id,String player,String op,MarketDispatcher.Payload payload){InventoryJournal.Intent i=new InventoryJournal.Intent();i.id=id;i.player=player;i.operation=op;i.payload=new Gson().toJson(payload);return i;}
 public static void main(String[] args)throws Exception{
  AuctionLedger ledger=new AuctionLedger(Files.createTempDirectory("fiesta-dispatch").resolve("state.json"));MarketDispatcher d=new MarketDispatcher(ledger);long now=System.currentTimeMillis();
  MarketDispatcher.Payload p=new MarketDispatcher.Payload();p.listing="listing-1";p.house="house";p.item="item";p.mode="bid";p.channel="barrel";p.feeRecipient="house";p.price=20;p.occurredAt=now;p.end=now+500;
  InventoryJournal.Intent create=intent("create-1","seller","create",p);d.apply(create);d.apply(create);if(ledger.listings().size()!=1)throw new AssertionError("duplicate listing");
  MarketDispatcher.Payload bid=new MarketDispatcher.Payload();bid.listing=p.listing;bid.price=20;bid.occurredAt=now+1;
  InventoryJournal.Intent b=intent("bid-1","buyer","bid",bid);d.apply(b);d.apply(b);if(!ledger.claims("buyer").isEmpty())throw new AssertionError("duplicate refund");
  ledger.settle(p.listing,now+600);if(ledger.claims("buyer").size()!=1)throw new AssertionError("winning item");
  System.out.println("Dispatcher replay tests passed: listing and bid are idempotent.");
 }
}
