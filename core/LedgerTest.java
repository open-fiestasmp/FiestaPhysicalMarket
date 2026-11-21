import com.fiesta.auction.AuctionLedger;
import java.nio.file.*;
import java.util.*;
public class LedgerTest {
 static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
 public static void main(String[] args)throws Exception{
  check(AuctionLedger.fee(10)==1 && AuctionLedger.payable(20)==21,"fee rounding");
  Path file=Files.createTempDirectory("fiesta-market-test").resolve("ledger.json");
  AuctionLedger a=new AuctionLedger(file);long now=System.currentTimeMillis();
  AuctionLedger.Listing fixed=a.create("house","seller","item-data",100,"fixed",0);a.buy(fixed.id,"buyer","operation-1");a.buy(fixed.id,"buyer","operation-1");
  check(a.claims("buyer").size()==1&&"item-data".equals(a.claims("buyer").get(0).item),"buyer item");
  check(a.claims("seller").size()==1&&a.claims("seller").get(0).emeralds==95,"seller net and idempotence");check(a.claims("house").get(0).emeralds==5,"house fee");
  try{a.buy(fixed.id,"other");throw new AssertionError("double purchase");}catch(IllegalArgumentException expected){}
  AuctionLedger.Listing bid=a.create("house","seller","diamond",20,"bid",now+1000);a.bid(bid.id,"bidder1",20,now);a.bid(bid.id,"bidder2",40,now);
  check(a.claims("bidder1").get(0).emeralds==20,"outbid refund");
  try{a.cancel(bid.id,"seller");throw new AssertionError("cancel bid");}catch(IllegalArgumentException expected){}
  a.settle(bid.id,now+1001);check(a.claims("bidder2").get(0).item.equals("diamond"),"winner item");
  AuctionLedger reload=new AuctionLedger(file);check(reload.claims("seller").size()==2,"claims persisted");check(reload.claims("house").size()==2,"fees persisted");
  AuctionLedger.Listing online=a.create("online-house","seller2","book",21,"fixed",0,"online-id","online-create",now,"online","server-owner");
  check(AuctionLedger.payable(online,21)==23,"online buyer pays rounded-up fee");a.buy(online.id,"buyer2");
  check(a.claims("seller2").get(0).emeralds==21&&a.claims("server-owner").get(0).emeralds==2,"online fee recipient");
  String partial=a.claims("seller2").get(0).id;a.acknowledgeEmeralds(partial,"seller2",10,"partial-op");a.acknowledgeEmeralds(partial,"seller2",10,"partial-op");
  check(a.claims("seller2").get(0).emeralds==11,"partial claim replay deducts once");
  try{a.acknowledgeEmeralds(partial,"seller2",12,"overdraw-op");throw new AssertionError("overdrawn claim");}catch(IllegalArgumentException expected){}
  AuctionLedger.Listing local=a.create("shop-owner","seller3","wood",21,"fixed",0,"local-id","local-create",now,"local",null);
  check(AuctionLedger.payable(local,21)==21,"local price");a.buy(local.id,"buyer3");check(a.claims("seller3").get(0).emeralds==21&&a.claims("shop-owner").isEmpty(),"no local fee");
  AuctionLedger.Listing h1=a.create("house-one","seller4","ore",20,"bid",now+2000,"house-one-listing","house-one-create",now,"barrel","same-owner");
  a.create("house-two","seller4","book",5,"fixed",0,"house-two-listing","house-two-create",now,"barrel","same-owner");a.bid(h1.id,"bidder3",20,now);
  try{a.closeHouse("house-one","barrel","wrong-owner");throw new AssertionError("wrong owner removed house");}catch(IllegalArgumentException expected){}
  check(a.closeHouse("house-one","barrel","same-owner")==1,"house close count");
  check(a.claims("seller4").stream().anyMatch(c->"ore".equals(c.item))&&a.claims("bidder3").get(0).emeralds==20,"house close returns item and bid");
  check(a.listings().stream().anyMatch(l->"house-two".equals(l.house)&&"active".equals(l.status)),"other house unaffected");
  System.out.println("Auction ledger tests passed: fixed sales, 5% fees, bid refunds, settlement, duplicate prevention, restart persistence.");
 }
}
