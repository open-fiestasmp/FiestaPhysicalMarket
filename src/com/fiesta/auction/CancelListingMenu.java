package com.fiesta.auction;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import java.util.*;

/** Seller cancellation confirmation; the callback must revalidate ownership and bids. */
public final class CancelListingMenu implements Listener{
 public interface Actions{void cancelListing(Player player,String id);void back(Player player);}
 private final Actions actions;public CancelListingMenu(Actions actions){this.actions=Objects.requireNonNull(actions);}
 public static final class View implements InventoryHolder{final Object origin;final UUID viewer;final String id;boolean consumed;Inventory inventory;View(Object origin,UUID viewer,String id){this.origin=origin;this.viewer=viewer;this.id=id;}public Inventory getInventory(){return inventory;}}
 private static ItemStack button(Material type,String name,String... text){ItemStack i=new ItemStack(type);ItemMeta m=i.getItemMeta();m.setDisplayName(name);m.setLore(Arrays.asList(text));i.setItemMeta(m);return i;}
 public Inventory create(UUID viewer,AuctionLedger.Listing listing){if(!"active".equals(listing.status)||!viewer.toString().equals(listing.seller)||listing.id==null)throw new IllegalArgumentException("Listing unavailable");View v=new View(this,viewer,listing.id);v.inventory=Bukkit.createInventory(v,27,"§2Your listing");v.inventory.setItem(11,button(Material.ORANGE_CONCRETE,"§eCancel listing","§7The item returns to your claims.","§7Auctions with bids cannot be cancelled."));v.inventory.setItem(15,button(Material.RED_CONCRETE,"§cBack"));return v.inventory;}
 public void open(Player p,AuctionLedger.Listing listing){p.openInventory(create(p.getUniqueId(),listing));}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)public void click(InventoryClickEvent e){if(!(e.getView().getTopInventory().getHolder() instanceof View))return;View v=(View)e.getView().getTopInventory().getHolder();if(v.origin!=this)return;boolean denied=e.isCancelled();e.setCancelled(true);if(denied||v.consumed||!(e.getWhoClicked() instanceof Player)||!v.viewer.equals(e.getWhoClicked().getUniqueId())||e.getClickedInventory()!=v.inventory||e.getClick()!=ClickType.LEFT)return;Player p=(Player)e.getWhoClicked();if(e.getRawSlot()==11){v.consumed=true;actions.cancelListing(p,v.id);}else if(e.getRawSlot()==15){v.consumed=true;actions.back(p);}}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof View&&((View)e.getView().getTopInventory().getHolder()).origin==this)e.setCancelled(true);}
}
