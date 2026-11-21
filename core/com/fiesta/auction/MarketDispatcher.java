package com.fiesta.auction;
import com.google.gson.Gson;
import java.io.IOException;
import java.util.Objects;
/** Replays saved transaction intents against an idempotent auction ledger. */
public final class MarketDispatcher implements TransactionCoordinator.Ledger {
 public static final class Payload {
  public String listing,house,item,mode,channel,feeRecipient;public long price,end,occurredAt,claimAmount,amountMilli,priceMilli,feeMilli;
 }
 private final AuctionLedger ledger;private final Gson gson=new Gson();
 public MarketDispatcher(AuctionLedger ledger){this.ledger=Objects.requireNonNull(ledger);}
 @Override public boolean applied(InventoryJournal.Intent intent){return ledger.processed(intent.id);}
 @Override public void apply(InventoryJournal.Intent intent)throws IOException {
  try {
   Payload p=gson.fromJson(intent.payload,Payload.class);
   if(p==null)throw new IOException("Missing transaction payload");
   switch(intent.operation){
    case "create":requireListing(p);ledger.create(p.house,intent.player,p.item,p.price,p.mode,p.end,p.listing,intent.id,p.occurredAt,p.channel,p.feeRecipient);break;
    case "buy":requireListing(p);ledger.buy(p.listing,intent.player,intent.id);break;
    case "bid":requireListing(p);ledger.bid(p.listing,intent.player,p.price,p.occurredAt,intent.id);break;
    case "claim":requireListing(p);if(p.claimAmount>0)ledger.acknowledgeEmeralds(p.listing,intent.player,p.claimAmount,intent.id);else ledger.acknowledgeClaim(p.listing,intent.player,intent.id);break;
    case "bank-deposit":ledger.bankDeposit(intent.player,p.amountMilli,intent.id);break;
    case "bank-withdraw":ledger.bankWithdraw(intent.player,p.amountMilli,intent.id);break;
    case "shop-buy":if(p.feeRecipient==null)throw new IOException("Missing shop fee recipient");ledger.bankShopPurchase(intent.player,p.feeRecipient,p.priceMilli,p.feeMilli,intent.id);break;
    default:throw new IOException("Unknown transaction operation");
   }
  }catch(com.google.gson.JsonParseException|IllegalArgumentException e){throw new IOException("Invalid or conflicting transaction intent",e);}
 }
 private static void requireListing(Payload payload)throws IOException{if(payload.listing==null)throw new IOException("Missing listing ID");}
}
