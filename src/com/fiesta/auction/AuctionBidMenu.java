package com.fiesta.auction;

import org.bukkit.Bukkit;
import org.bukkit.Material;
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

/** Bid quote view. The callback must reread the listing and validate the quote before payment. */
public final class AuctionBidMenu implements Listener {
 public interface Actions {void confirm(Player player,String listingId,long bid,long total);void cancel(Player player);}
 private final Actions actions;
 public AuctionBidMenu(Actions actions){this.actions=Objects.requireNonNull(actions);}
 public static final class View implements InventoryHolder {
  final Object origin;
  final UUID viewer;final String listing;final AuctionLedger.Listing snapshot;final long bid,total;Inventory inventory;boolean consumed;
  View(Object origin,UUID viewer,AuctionLedger.Listing snapshot,long bid,long total){this.origin=origin;this.viewer=viewer;this.listing=snapshot.id;this.snapshot=snapshot;this.bid=bid;this.total=total;}
  @Override public Inventory getInventory(){return inventory;}
 }
 private static ItemStack button(Material type,String name,String... lore){ItemStack i=new ItemStack(type);ItemMeta m=i.getItemMeta();m.setDisplayName(name);m.setLore(Arrays.asList(lore));i.setItemMeta(m);return i;}
 public Inventory create(UUID viewer,AuctionLedger.Listing l,long bid){
  Objects.requireNonNull(viewer);Objects.requireNonNull(l);
  if(!"active".equals(l.status)||!"bid".equals(l.mode)||l.id==null||l.id.isBlank()||l.end<=System.currentTimeMillis()||bid<l.price||bid<=l.bid)throw new IllegalArgumentException("Bid is no longer valid");
  long total=AuctionLedger.payable(l,bid);AuctionLedger.Listing snapshot=new AuctionLedger.Listing();snapshot.id=l.id;snapshot.status=l.status;snapshot.mode=l.mode;snapshot.channel=l.channel;snapshot.price=l.price;snapshot.bid=l.bid;snapshot.end=l.end;
  View v=new View(this,viewer,snapshot,bid,total);v.inventory=Bukkit.createInventory(v,27,"§2Confirm auction bid");
  v.inventory.setItem(11,button(Material.LIME_CONCRETE,"§aConfirm bid","§7Bid: §f"+bid+" emeralds","§7Your total: §f"+total+" emeralds","§7Outbid payments can be collected in claims."));
  v.inventory.setItem(15,button(Material.RED_CONCRETE,"§cCancel"));
  v.inventory.setItem(19,button(Material.EMERALD,"§aAdd 1 emerald"));v.inventory.setItem(20,button(Material.EMERALD,"§aAdd 10 emeralds"));v.inventory.setItem(21,button(Material.EMERALD_BLOCK,"§aAdd 64 emeralds"));return v.inventory;
 }
 public void open(Player player,AuctionLedger.Listing listing,long bid){player.openInventory(create(player.getUniqueId(),listing,bid));}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
 public void click(InventoryClickEvent e){
  if(!(e.getView().getTopInventory().getHolder() instanceof View))return;View v=(View)e.getView().getTopInventory().getHolder();if(v.origin!=this)return;boolean denied=e.isCancelled();e.setCancelled(true);
  if(denied||v.consumed||!(e.getWhoClicked() instanceof Player)||!v.viewer.equals(e.getWhoClicked().getUniqueId())||e.getClickedInventory()!=v.inventory||e.getClick()!=ClickType.LEFT)return;
  Player p=(Player)e.getWhoClicked();if(e.getRawSlot()==11){v.consumed=true;actions.confirm(p,v.listing,v.bid,v.total);}else if(e.getRawSlot()==15){v.consumed=true;actions.cancel(p);}
  else if(e.getRawSlot()>=19&&e.getRawSlot()<=21){long increment=e.getRawSlot()==19?1:e.getRawSlot()==20?10:64;try{long next=Math.addExact(v.bid,increment);v.consumed=true;open(p,v.snapshot,next);}catch(IllegalArgumentException|ArithmeticException ex){p.sendMessage("§cThat bid cannot be increased further.");}}
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
 public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof View && ((View)e.getView().getTopInventory().getHolder()).origin==this)e.setCancelled(true);}
}
