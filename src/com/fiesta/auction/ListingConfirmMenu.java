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

/** Listing quote only; the caller must recheck the held item, owner, and quote before escrow. */
public final class ListingConfirmMenu implements Listener {
 public interface Actions {void confirm(Player player,String fingerprint,String channel,String mode,String house,long price,long durationMillis);void cancel(Player player);}
 private final Actions actions;
 public ListingConfirmMenu(Actions actions){this.actions=Objects.requireNonNull(actions);}
 public static final class View implements InventoryHolder {
  final Object origin;
  final UUID viewer;final String fingerprint,channel,mode,house;final long price,duration;Inventory inventory;boolean consumed;
  View(Object origin,UUID viewer,String fingerprint,String channel,String mode,String house,long price,long duration){this.origin=origin;this.viewer=viewer;this.fingerprint=fingerprint;this.channel=channel;this.mode=mode;this.house=house;this.price=price;this.duration=duration;}
  @Override public Inventory getInventory(){return inventory;}
 }
 private static ItemStack button(Material type,String name,String... lore){ItemStack i=new ItemStack(type);ItemMeta m=i.getItemMeta();m.setDisplayName(name);m.setLore(Arrays.asList(lore));i.setItemMeta(m);return i;}
 public Inventory create(UUID viewer,ItemStack item,String channel,String mode,String house,long price,long durationMillis){
  Objects.requireNonNull(viewer);Objects.requireNonNull(item);
  if(item.getType().isAir()||item.getAmount()<=0||house==null||house.isBlank()||!Set.of("barrel","local","online").contains(channel)||!Set.of("fixed","bid").contains(mode)||price<=0)throw new IllegalArgumentException("Invalid listing");
  if("bid".equals(mode)&&(durationMillis<60000||durationMillis>604800000L))throw new IllegalArgumentException("Invalid auction duration");
  long fee="local".equals(channel)?0:AuctionLedger.fee(price);long seller="barrel".equals(channel)?price-fee:price;
  long buyer="online".equals(channel)?AuctionLedger.payable(price):price;
  String fingerprint=InventoryJournal.fingerprint(item.serializeAsBytes());
  View v=new View(this,viewer,fingerprint,channel,mode,house,price,durationMillis);v.inventory=Bukkit.createInventory(v,27,"§2Confirm listing");v.inventory.setItem(13,item.clone());
  v.inventory.setItem(11,button(Material.LIME_CONCRETE,"§aConfirm listing","§7"+("bid".equals(mode)?"Starting bid: ":"Price: ")+price+" emeralds","§7"+("bid".equals(mode)?"At starting bid:":"Sale details:"),"§7Seller receives: "+seller+" emeralds","§7Buyer pays: "+buyer+" emeralds","§7Fee: "+fee+" emeralds, rounded up","§7The item enters escrow."));
  v.inventory.setItem(15,button(Material.RED_CONCRETE,"§cCancel"));return v.inventory;
 }
 public void open(Player player,ItemStack item,String channel,String mode,String house,long price,long durationMillis){player.openInventory(create(player.getUniqueId(),item,channel,mode,house,price,durationMillis));}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
 public void click(InventoryClickEvent e){
  if(!(e.getView().getTopInventory().getHolder() instanceof View))return;View v=(View)e.getView().getTopInventory().getHolder();if(v.origin!=this)return;boolean denied=e.isCancelled();e.setCancelled(true);
  if(denied||v.consumed||!(e.getWhoClicked() instanceof Player)||!v.viewer.equals(e.getWhoClicked().getUniqueId())||e.getClickedInventory()!=v.inventory||e.getClick()!=ClickType.LEFT)return;
  Player p=(Player)e.getWhoClicked();if(e.getRawSlot()==11){v.consumed=true;actions.confirm(p,v.fingerprint,v.channel,v.mode,v.house,v.price,v.duration);}else if(e.getRawSlot()==15){v.consumed=true;actions.cancel(p);}
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
 public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof View && ((View)e.getView().getTopInventory().getHolder()).origin==this)e.setCancelled(true);}
}
