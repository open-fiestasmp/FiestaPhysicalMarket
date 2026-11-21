package com.fiesta.auction;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import java.util.*;
import java.util.function.Supplier;

/** Read-only market presentation. Callbacks must independently authorize and revalidate every transaction. */
public final class MarketMenu implements Listener {
 public interface Actions {
  void select(Player player,String listingId);
  void claims(Player player);
  void list(Player player,String channel,String mode,String house);
  default void switchMode(Player player,String channel,String mode,String house){}
 }
 private static final int PAGE_SIZE=45;
 private final Supplier<List<AuctionLedger.Listing>> listings;
 private final Actions actions;
 public MarketMenu(Supplier<List<AuctionLedger.Listing>> listings,Actions actions){this.listings=Objects.requireNonNull(listings);this.actions=Objects.requireNonNull(actions);}
 public static final class View implements InventoryHolder {
  final Object origin;
  final UUID viewer; final String channel,mode,house; final int page; final Map<Integer,String> entries=new HashMap<>();
  Inventory inventory; boolean previous,next;
  View(Object origin,UUID viewer,String channel,String mode,String house,int page){this.origin=origin;this.viewer=viewer;this.channel=channel;this.mode=mode;this.house=house;this.page=page;}
  @Override public Inventory getInventory(){return inventory;}
 }
 private static ItemStack button(Material type,String title,String... description){
  ItemStack item=new ItemStack(type);ItemMeta meta=item.getItemMeta();meta.setDisplayName(title);meta.setLore(Arrays.asList(description));item.setItemMeta(meta);return item;
 }
 private static ItemStack preview(AuctionLedger.Listing listing){
  ItemStack item;
  try {
   if(listing.item==null||listing.item.length()>6_000_000)throw new IllegalArgumentException();
   item=ItemStack.deserializeBytes(Base64.getDecoder().decode(listing.item));
   if(item.getType().isAir())throw new IllegalArgumentException();
  }catch(RuntimeException ex){return button(Material.BARRIER,"§cItem unavailable","§7This listing cannot be previewed.");}
  item=item.clone();ItemMeta meta=item.getItemMeta();List<String> lore=meta.hasLore()?new ArrayList<>(meta.getLore()):new ArrayList<>();
  long price="bid".equals(listing.mode)&&listing.bid>0?listing.bid:listing.price;
  lore.add("");lore.add("§e"+("bid".equals(listing.mode)?"Current bid: ":"Price: ")+price+" emeralds");
  if("online".equals(listing.channel)){
   try{lore.add("§7Buyer pays "+AuctionLedger.payable(listing,price)+" including fee");}catch(RuntimeException ex){lore.add("§cInvalid price");}
  } else if("barrel".equals(listing.channel))lore.add("§7Barrel owner receives 5%, rounded up");
  else lore.add("§7No local shop fee");
  if("bid".equals(listing.mode))lore.add("§7Ends: "+java.time.Instant.ofEpochMilli(listing.end));
  lore.add("§aClick to view details");meta.setLore(lore);item.setItemMeta(meta);return item;
 }
 public Inventory create(UUID viewer,String channel,String mode,String house,int requestedPage){
  Objects.requireNonNull(viewer);if(!Set.of("online","barrel","local").contains(channel)||!Set.of("fixed","bid").contains(mode))throw new IllegalArgumentException("Invalid view");
  if(!"online".equals(channel)&&(house==null||house.isBlank()))throw new IllegalArgumentException("Missing owner");
  List<AuctionLedger.Listing> filtered=new ArrayList<>();long now=System.currentTimeMillis();
  for(AuctionLedger.Listing l:listings.get())if("active".equals(l.status)&&channel.equals(l.channel)&&mode.equals(l.mode)&&(house==null||house.equals(l.house))&&(!"bid".equals(mode)||l.end>now))filtered.add(l);
  int last=filtered.isEmpty()?0:(filtered.size()-1)/PAGE_SIZE;int page=Math.max(0,Math.min(requestedPage,last));
  View view=new View(this,viewer,channel,mode,house,page);view.inventory=Bukkit.createInventory(view,54,"§2Fiesta "+("bid".equals(mode)?"Auctions":"Shop")+" §8("+(page+1)+"/"+(last+1)+")");
  int offset=page*PAGE_SIZE;for(int i=offset;i<Math.min(offset+PAGE_SIZE,filtered.size());i++){
   AuctionLedger.Listing listing=filtered.get(i);int slot=i-offset;view.entries.put(slot,listing.id);view.inventory.setItem(slot,preview(listing));
  }
  view.previous=page>0;view.next=page<last;
  if(view.previous)view.inventory.setItem(45,button(Material.ARROW,"§ePrevious page"));
  view.inventory.setItem(48,button(Material.CHEST,"§aYour claims","§7Collect purchased items and emeralds."));
  if("barrel".equals(channel))view.inventory.setItem(49,button(Material.COMPASS,"§eSwitch to "+("bid".equals(mode)?"fixed prices":"auctions")));
  view.inventory.setItem(50,button(Material.EMERALD,"§aCreate listing","§7Hold the item you want to list."));
  if(view.next)view.inventory.setItem(53,button(Material.ARROW,"§eNext page"));
  return view.inventory;
 }
 public void open(Player player,String channel,String mode,String house,int page){player.openInventory(create(player.getUniqueId(),channel,mode,house,page));}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
 public void click(InventoryClickEvent event){
  if(!(event.getView().getTopInventory().getHolder() instanceof View))return;
  View view=(View)event.getView().getTopInventory().getHolder();if(view.origin!=this)return;boolean alreadyCancelled=event.isCancelled();event.setCancelled(true);
  if(alreadyCancelled)return;
  HumanEntity who=event.getWhoClicked();if(!(who instanceof Player)||!view.viewer.equals(who.getUniqueId()))return;
  if(event.getClickedInventory()!=view.inventory||event.getClick()!=ClickType.LEFT)return;
  Player player=(Player)who;int slot=event.getRawSlot();String id=view.entries.get(slot);
  if(id!=null){actions.select(player,id);return;}
  if(slot==45&&view.previous)open(player,view.channel,view.mode,view.house,view.page-1);
  else if(slot==53&&view.next)open(player,view.channel,view.mode,view.house,view.page+1);
  else if(slot==48)actions.claims(player);
  else if(slot==49&&"barrel".equals(view.channel))actions.switchMode(player,view.channel,view.mode,view.house);
  else if(slot==50)actions.list(player,view.channel,view.mode,view.house);
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
 public void drag(InventoryDragEvent event){if(event.getView().getTopInventory().getHolder() instanceof View && ((View)event.getView().getTopInventory().getHolder()).origin==this)event.setCancelled(true);}
}
