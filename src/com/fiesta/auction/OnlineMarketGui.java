package com.fiesta.auction;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import java.io.IOException;
import java.util.*;

/** Staged online GUI wiring. Register only on an isolated test server until recovery is integrated. */
public final class OnlineMarketGui {
 private final MarketService service;private final MarketMenu browse;private final PurchaseConfirmMenu purchase;
 private final MarketRecoveryGuard recovery;
 private final AuctionBidMenu bids;private final ClaimMenu claims;private final ListingConfirmMenu listing;
 private final ListingPriceMenu prices;
 private final CancelListingMenu cancelListing;
 public OnlineMarketGui(MarketService service){
  this(service,new MarketRecoveryGuard(service));
 }
 public OnlineMarketGui(MarketService service,MarketRecoveryGuard recovery){
  this.service=Objects.requireNonNull(service);
  this.recovery=Objects.requireNonNull(recovery);
  cancelListing=new CancelListingMenu(new CancelListingMenu.Actions(){public void cancelListing(Player p,String id){perform(p,()->{AuctionLedger.Listing l=find(id);if(!"online".equals(l.channel))throw new IOException("Listing unavailable");service.cancel(p,id);},"Listing cancelled. Collect the item from claims.");}public void back(Player p){p.closeInventory();}});
  purchase=new PurchaseConfirmMenu(new PurchaseConfirmMenu.Actions(){
   public void confirm(Player p,String id,long price,long total){perform(p,()->service.buyQuoted(p,id,price,total),"Purchase complete. Collect it from your claims.");}
   public void cancel(Player p){p.closeInventory();}
  });
  bids=new AuctionBidMenu(new AuctionBidMenu.Actions(){
   public void confirm(Player p,String id,long bid,long total){perform(p,()->service.bidQuoted(p,id,bid,total),"Bid placed. If you are outbid, collect your refund from claims.");}
   public void cancel(Player p){p.closeInventory();}
  });
  claims=new ClaimMenu(id->service.claims(Bukkit.getPlayer(id)),(p,id)->perform(p,()->service.claim(p,id),"Collected what fits. Check your remaining claims."));
  listing=new ListingConfirmMenu(new ListingConfirmMenu.Actions(){
   public void confirm(Player p,String fingerprint,String channel,String mode,String house,long price,long duration){
    if(!"online".equals(channel)||!"online".equals(house)){p.sendMessage("§cInvalid market.");return;}
    perform(p,()->service.listQuoted(p,house,price,"bid".equals(mode),duration,channel,fingerprint),"Listing created.");
   }
   public void cancel(Player p){p.closeInventory();}
  });
  prices=new ListingPriceMenu(new ListingPriceMenu.Actions(){
   public void quote(Player p,String channel,String mode,String house,long price,long duration){if(!"online".equals(channel)||!"online".equals(house)){p.closeInventory();return;}proposeListing(p,price,"bid".equals(mode),duration);}
   public void cancel(Player p){p.closeInventory();}
  });
  browse=new MarketMenu(service::listings,new MarketMenu.Actions(){
   public void select(Player p,String id){
    try{
     if(!recovery.authorized(p))throw new IOException("Not authenticated");
     AuctionLedger.Listing l=find(id);if(!"online".equals(l.channel))throw new IOException("Listing unavailable.");
     if(l.seller.equals(p.getUniqueId().toString()))cancelListing.open(p,l);
     else if("fixed".equals(l.mode))purchase.open(p,l);
     else if("bid".equals(l.mode)){long minimum=l.bid==0?l.price:Math.max(l.price,Math.addExact(l.bid,1));bids.open(p,l,minimum);}
     else throw new IOException("Listing unavailable.");
    }catch(IOException|IllegalArgumentException|ArithmeticException ex){p.sendMessage("§cListing unavailable or changed.");}
   }
   public void claims(Player p){if(recovery.authorized(p))OnlineMarketGui.this.claims.open(p,0);else p.closeInventory();}
   public void list(Player p,String channel,String mode,String house){if(recovery.authorized(p))prices.open(p,"online",mode,"online",1,3600000L);else p.closeInventory();}
  });
 }
 private interface Operation{void run()throws IOException;}
 private void perform(Player p,Operation operation,String success){
  if(!recovery.authorized(p)){p.closeInventory();p.sendMessage("§cAuthenticate before using the market.");return;}
  try{operation.run();p.closeInventory();p.sendMessage("§a"+success);}
  catch(IOException|RuntimeException ex){p.closeInventory();if(recovery.recoverOrLock(p))p.sendMessage("§eTrade interrupted. Check your listings and claims before retrying.");Bukkit.getLogger().warning("[FiestaMarket] Operation interrupted for "+p.getUniqueId()+": "+ex.getClass().getSimpleName());}
 }
 private AuctionLedger.Listing find(String id)throws IOException{
  for(AuctionLedger.Listing l:service.listings())if(id.equals(l.id)&&"active".equals(l.status))return l;
  throw new IOException("Listing unavailable");
 }
 public void registerForTesting(Plugin plugin){
  for(org.bukkit.event.Listener listener:List.of(recovery,browse,purchase,bids,claims,listing,prices,cancelListing))Bukkit.getPluginManager().registerEvents(listener,plugin);
 }
 public void openShop(Player p){if(recovery.authorized(p))browse.open(p,"online","fixed",null,0);}
 public void openAuctions(Player p){if(recovery.authorized(p))browse.open(p,"online","bid",null,0);}
 public void openClaims(Player p){if(recovery.authorized(p))claims.open(p,0);}
 public void proposeListing(Player p,long price,boolean auction,long duration){
  if(!recovery.authorized(p)){p.closeInventory();return;}
  ItemStack held=p.getInventory().getItemInMainHand();
  try{listing.open(p,held,"online",auction?"bid":"fixed","online",price,duration);}
  catch(IllegalArgumentException|ArithmeticException ex){p.sendMessage("§cHold an item and choose a valid price and duration.");}
 }
}
