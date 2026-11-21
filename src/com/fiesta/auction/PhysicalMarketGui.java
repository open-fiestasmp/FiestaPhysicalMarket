package com.fiesta.auction;

import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import java.io.IOException;
import java.util.*;

/** Staged physical marketplace. Every callback validates the marked block and distance again. */
public final class PhysicalMarketGui implements Listener {
 private final MarketService service;private final MarketRecoveryGuard guard;private final NamespacedKey auctionKey,shopKey,marketKey;
 private final Map<UUID,Context> contexts=new HashMap<>();private final MarketMenu browse;private final PurchaseConfirmMenu purchase;private final AuctionBidMenu bids;private final ListingConfirmMenu listing;private final ClaimMenu claims;
 private final ListingPriceMenu prices;
 private final CancelListingMenu cancelListing;
 private record Context(Location block,String channel,String owner,String marketId){}
 public PhysicalMarketGui(MarketService service,MarketRecoveryGuard guard,NamespacedKey auctionKey,NamespacedKey shopKey){
  this.service=Objects.requireNonNull(service);this.guard=Objects.requireNonNull(guard);this.auctionKey=Objects.requireNonNull(auctionKey);this.shopKey=Objects.requireNonNull(shopKey);this.marketKey=new NamespacedKey(shopKey.getNamespace(),"fiesta_market_id");
  cancelListing=new CancelListingMenu(new CancelListingMenu.Actions(){public void cancelListing(Player p,String id){run(p,()->{matches(id,valid(p));service.cancel(p,id);},"Listing cancelled. Collect the item from claims.");}public void back(Player p){p.closeInventory();}});
  purchase=new PurchaseConfirmMenu(new PurchaseConfirmMenu.Actions(){
   public void confirm(Player p,String id,long price,long total){run(p,()->{Context c=valid(p);matches(id,c);service.buyQuoted(p,id,price,total);},"Purchase complete. Collect it in claims.");}
   public void cancel(Player p){p.closeInventory();}
  });
  bids=new AuctionBidMenu(new AuctionBidMenu.Actions(){
   public void confirm(Player p,String id,long amount,long total){run(p,()->{Context c=valid(p);matches(id,c);service.bidQuoted(p,id,amount,total);},"Bid placed.");}
   public void cancel(Player p){p.closeInventory();}
  });
  listing=new ListingConfirmMenu(new ListingConfirmMenu.Actions(){
   public void confirm(Player p,String fingerprint,String channel,String mode,String house,long price,long duration){run(p,()->{
    Context c=valid(p);if(!c.channel.equals(channel)||!c.marketId.equals(house))throw new IOException("Market changed");
    if("local".equals(channel)&&!p.getUniqueId().toString().equals(c.owner))throw new IOException("Only shop owner may list");
    service.listQuotedPhysical(p,house,c.owner,price,"bid".equals(mode),duration,channel,fingerprint);
   },"Listing created.");}
   public void cancel(Player p){p.closeInventory();}
  });
  prices=new ListingPriceMenu(new ListingPriceMenu.Actions(){
   public void quote(Player p,String channel,String mode,String house,long price,long duration){try{Context c=valid(p);if(!c.channel.equals(channel)||!c.marketId.equals(house))throw new IOException("Market changed");proposeListing(p,price,"bid".equals(mode),duration);}catch(IOException|IllegalArgumentException e){p.closeInventory();p.sendMessage("§cListing unavailable.");}}
   public void cancel(Player p){p.closeInventory();}
  });
  claims=new ClaimMenu(id->{Player p=Bukkit.getPlayer(id);return p==null?List.of():service.claims(p);},(p,id)->run(p,()->service.claim(p,id),"Collected what fits. Check your remaining claims."));
  browse=new MarketMenu(service::listings,new MarketMenu.Actions(){
   public void select(Player p,String id){try{Context c=valid(p);AuctionLedger.Listing l=matches(id,c);if(l.seller.equals(p.getUniqueId().toString()))cancelListing.open(p,l);else if("fixed".equals(l.mode))purchase.open(p,l);else if("bid".equals(l.mode)){long amount=l.bid==0?l.price:Math.max(l.price,Math.addExact(l.bid,1));bids.open(p,l,amount);}}catch(IOException|RuntimeException e){p.closeInventory();p.sendMessage("§cThis market or listing is no longer available.");}}
   public void claims(Player p){if(guard.authorized(p))claims.open(p,0);else p.closeInventory();}
   public void switchMode(Player p,String channel,String mode,String house){try{Context c=valid(p);if(!c.channel.equals(channel)||!c.marketId.equals(house))throw new IOException("Market changed");browse.open(p,channel,"bid".equals(mode)?"fixed":"bid",house,0);}catch(IOException ex){p.closeInventory();p.sendMessage("§cMarket unavailable.");}}
   public void list(Player p,String channel,String mode,String house){try{Context c=valid(p);if(!c.channel.equals(channel)||!c.marketId.equals(house)||("local".equals(channel)&&!c.owner.equals(p.getUniqueId().toString())))throw new IOException("Not authorized");prices.open(p,channel,mode,house,1,3600000L);}catch(IOException ex){p.closeInventory();p.sendMessage("§cYou cannot list here.");}}
  });
 }
 private interface Work{void run()throws IOException;}
 private void run(Player p,Work w,String ok){if(!guard.authorized(p)){p.closeInventory();return;}try{w.run();p.closeInventory();p.sendMessage("§a"+ok);}catch(IOException|RuntimeException e){p.closeInventory();if(guard.recoverOrLock(p))p.sendMessage("§eTrade interrupted. Check your listings and claims before retrying.");}}
 private String owner(Block b,NamespacedKey key){if(b==null||b.getType()!=Material.BARREL||!(b.getState() instanceof TileState))return null;return ((TileState)b.getState()).getPersistentDataContainer().get(key,PersistentDataType.STRING);}
 private Context context(Block b){String shop=owner(b,shopKey),auction=owner(b,auctionKey);if(shop!=null&&auction!=null)return null;String id=shop!=null?shop:auction;if(id==null)return null;try{UUID.fromString(id);}catch(IllegalArgumentException e){return null;}
  String market=((TileState)b.getState()).getPersistentDataContainer().get(marketKey,PersistentDataType.STRING);
  if(market==null){String legacy=b.getWorld().getUID()+":"+b.getX()+":"+b.getY()+":"+b.getZ();market=UUID.nameUUIDFromBytes(legacy.getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();}
  try{UUID.fromString(market);}catch(IllegalArgumentException e){return null;}return new Context(b.getLocation(),shop!=null?"local":"barrel",id,market);}
 private Context valid(Player p)throws IOException{
  if(!guard.authorized(p))throw new IOException("Not authenticated");Context c=contexts.get(p.getUniqueId());if(c==null||p.getWorld()!=c.block.getWorld()||p.getLocation().distanceSquared(c.block.clone().add(.5,.5,.5))>64)throw new IOException("Too far from market");
  Context actual=context(c.block.getBlock());if(actual==null||!actual.channel.equals(c.channel)||!actual.owner.equals(c.owner)||!actual.marketId.equals(c.marketId))throw new IOException("Market changed");return c;
 }
 private AuctionLedger.Listing matches(String id,Context c)throws IOException{for(AuctionLedger.Listing l:service.listings())if(id.equals(l.id)&&"active".equals(l.status)&&c.channel.equals(l.channel)&&c.marketId.equals(l.house)&&c.owner.equals(l.feeRecipient))return l;throw new IOException("Listing unavailable");}
 public void open(Player p,Block block,boolean auction)throws IOException{Context c=context(block);if(c==null||("local".equals(c.channel)&&auction))throw new IOException("Not this type of market");contexts.put(p.getUniqueId(),c);valid(p);browse.open(p,c.channel,auction?"bid":"fixed",c.marketId,0);}
 public void proposeListing(Player p,long price,boolean auction,long duration)throws IOException{Context c=valid(p);if("local".equals(c.channel)&&(!c.owner.equals(p.getUniqueId().toString())||auction))throw new IOException("Only the owner can list in a local shop");listing.open(p,p.getInventory().getItemInMainHand(),c.channel,auction?"bid":"fixed",c.marketId,price,duration);}
 /** Converts one ordinary barrel into an owner-bound local shop item. */
 public void makeShop(Player p)throws IOException{ItemStack item=p.getInventory().getItemInMainHand();if(item.getType()!=Material.BARREL||item.getAmount()!=1||item.hasItemMeta())throw new IOException("Hold one plain barrel");ItemMeta meta=item.getItemMeta();meta.setDisplayName("§aFiesta Shop Barrel");meta.setLore(List.of("§7Owner: "+p.getName(),"§7Local sales have no fee."));meta.getPersistentDataContainer().set(shopKey,PersistentDataType.STRING,p.getUniqueId().toString());item.setItemMeta(meta);}
 public void makeAuction(Player p)throws IOException{ItemStack item=p.getInventory().getItemInMainHand();if(item.getType()!=Material.BARREL||item.getAmount()!=1||item.hasItemMeta())throw new IOException("Hold one plain barrel");ItemMeta meta=item.getItemMeta();meta.setDisplayName("§aAuction House Barrel");meta.setLore(List.of("§7Owner: "+p.getName(),"§7Auction house fee is 5%."));meta.getPersistentDataContainer().set(auctionKey,PersistentDataType.STRING,p.getUniqueId().toString());item.setItemMeta(meta);}
 public void registerForTesting(Plugin plugin){for(Listener l:List.of(this,browse,purchase,bids,listing,claims,prices,cancelListing))Bukkit.getPluginManager().registerEvents(l,plugin);}
 @EventHandler public void quit(PlayerQuitEvent e){contexts.remove(e.getPlayer().getUniqueId());}
 @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void place(BlockPlaceEvent e){ItemMeta m=e.getItemInHand().getItemMeta();if(m==null)return;String shop=m.getPersistentDataContainer().get(shopKey,PersistentDataType.STRING),auction=m.getPersistentDataContainer().get(auctionKey,PersistentDataType.STRING);if(shop==null&&auction==null)return;if(shop!=null&&auction!=null){e.setCancelled(true);return;}String id=shop!=null?shop:auction;NamespacedKey key=shop!=null?shopKey:auctionKey;if(!id.equals(e.getPlayer().getUniqueId().toString())||e.getBlockPlaced().getType()!=Material.BARREL||!(e.getBlockPlaced().getState() instanceof TileState)){e.setCancelled(true);return;}TileState s=(TileState)e.getBlockPlaced().getState();s.getPersistentDataContainer().set(key,PersistentDataType.STRING,id);s.getPersistentDataContainer().set(marketKey,PersistentDataType.STRING,UUID.randomUUID().toString());if(!s.update(true,false))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void interact(PlayerInteractEvent e){if(e.getAction()!=Action.RIGHT_CLICK_BLOCK||e.getHand()!=EquipmentSlot.HAND)return;Context c=context(e.getClickedBlock());if(c==null)return;e.setCancelled(true);try{open(e.getPlayer(),e.getClickedBlock(),"barrel".equals(c.channel));}catch(IOException ex){e.getPlayer().sendMessage("§cMarket unavailable.");}}
 @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void breakBlock(BlockBreakEvent e){Context c=context(e.getBlock());if(c==null)return;if(!c.owner.equals(e.getPlayer().getUniqueId().toString())||!guard.authorized(e.getPlayer())){e.setCancelled(true);e.getPlayer().sendMessage("§cOnly the authenticated owner can remove this market.");return;}try{int count=service.closePhysicalMarket(c.marketId,c.channel,c.owner);if(count>0)e.getPlayer().sendMessage("§eMarket removed: "+count+" listings returned to claims; bids refunded to claims.");}catch(IOException|RuntimeException ex){e.setCancelled(true);e.getPlayer().sendMessage("§cMarket removal paused; its listings remain in the recovery ledger.");}}
 @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void explode(EntityExplodeEvent e){e.blockList().removeIf(b->context(b)!=null);}
 @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void explodeBlock(BlockExplodeEvent e){e.blockList().removeIf(b->context(b)!=null);}
 @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void piston(BlockPistonExtendEvent e){if(e.getBlocks().stream().anyMatch(b->context(b)!=null))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void piston(BlockPistonRetractEvent e){if(e.getBlocks().stream().anyMatch(b->context(b)!=null))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void hopper(InventoryMoveItemEvent e){if((e.getSource().getLocation()!=null&&context(e.getSource().getLocation().getBlock())!=null)||(e.getDestination().getLocation()!=null&&context(e.getDestination().getLocation().getBlock())!=null))e.setCancelled(true);}
}
