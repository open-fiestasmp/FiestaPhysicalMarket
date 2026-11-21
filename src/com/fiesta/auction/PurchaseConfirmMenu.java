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

/** Confirmation UI only. The caller must reread and validate the listing before taking payment. */
public final class PurchaseConfirmMenu implements Listener {
 public interface Actions {void confirm(Player player,String listingId,long quotedPrice,long quotedTotal);void cancel(Player player);}
 private final Actions actions;
 public PurchaseConfirmMenu(Actions actions){this.actions=Objects.requireNonNull(actions);}
 public static final class View implements InventoryHolder {
  final Object origin;
  final UUID viewer;final String listing;final long price,total;Inventory inventory;boolean consumed;
  View(Object origin,UUID viewer,String listing,long price,long total){this.origin=origin;this.viewer=viewer;this.listing=listing;this.price=price;this.total=total;}
  @Override public Inventory getInventory(){return inventory;}
 }
 private static ItemStack button(Material material,String name,String... lore){ItemStack item=new ItemStack(material);ItemMeta meta=item.getItemMeta();meta.setDisplayName(name);meta.setLore(Arrays.asList(lore));item.setItemMeta(meta);return item;}
 public Inventory create(UUID viewer,AuctionLedger.Listing listing){
  Objects.requireNonNull(viewer);Objects.requireNonNull(listing);
  if(!"active".equals(listing.status)||!"fixed".equals(listing.mode)||listing.id==null||listing.id.isBlank())throw new IllegalArgumentException("Unavailable listing");
  long total=AuctionLedger.payable(listing,listing.price);ItemStack item;
  try{if(listing.item==null||listing.item.length()>6_000_000)throw new IllegalArgumentException();item=ItemStack.deserializeBytes(Base64.getDecoder().decode(listing.item));if(item.getType().isAir())throw new IllegalArgumentException();}
  catch(RuntimeException ex){throw new IllegalArgumentException("Unavailable item",ex);}
  View view=new View(this,viewer,listing.id,listing.price,total);view.inventory=Bukkit.createInventory(view,27,"§2Confirm purchase");
  view.inventory.setItem(13,item.clone());
  view.inventory.setItem(11,button(Material.LIME_CONCRETE,"§aConfirm purchase","§7Item price: §f"+listing.price+" emeralds","§7Your total: §f"+total+" emeralds","§7The item will be available in claims."));
  view.inventory.setItem(15,button(Material.RED_CONCRETE,"§cCancel"));return view.inventory;
 }
 public void open(Player player,AuctionLedger.Listing listing){player.openInventory(create(player.getUniqueId(),listing));}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
 public void click(InventoryClickEvent event){
  if(!(event.getView().getTopInventory().getHolder() instanceof View))return;
  View view=(View)event.getView().getTopInventory().getHolder();if(view.origin!=this)return;boolean denied=event.isCancelled();event.setCancelled(true);
  if(denied||view.consumed||!(event.getWhoClicked() instanceof Player)||!view.viewer.equals(event.getWhoClicked().getUniqueId())||event.getClickedInventory()!=view.inventory||event.getClick()!=ClickType.LEFT)return;
  Player player=(Player)event.getWhoClicked();if(event.getRawSlot()==11){view.consumed=true;actions.confirm(player,view.listing,view.price,view.total);}
  else if(event.getRawSlot()==15){view.consumed=true;actions.cancel(player);}
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
 public void drag(InventoryDragEvent event){if(event.getView().getTopInventory().getHolder() instanceof View && ((View)event.getView().getTopInventory().getHolder()).origin==this)event.setCancelled(true);}
}
