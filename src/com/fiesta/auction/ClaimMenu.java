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
import java.util.function.Function;

/** Claim UI; callback must recheck claim ownership and inventory space at execution. */
public final class ClaimMenu implements Listener {
 public interface Actions {void claim(Player player,String claimId);}
 private final Function<UUID,List<AuctionLedger.Claim>> claims;private final Actions actions;
 public ClaimMenu(Function<UUID,List<AuctionLedger.Claim>> claims,Actions actions){this.claims=Objects.requireNonNull(claims);this.actions=Objects.requireNonNull(actions);}
 public static final class View implements InventoryHolder {
  final Object origin;
  final UUID viewer;final int page;final Map<Integer,String> entries=new HashMap<>();Inventory inventory;boolean previous,next;
  View(Object origin,UUID viewer,int page){this.origin=origin;this.viewer=viewer;this.page=page;}
  @Override public Inventory getInventory(){return inventory;}
 }
 private static ItemStack label(Material material,String title,String... text){ItemStack item=new ItemStack(material);ItemMeta meta=item.getItemMeta();meta.setDisplayName(title);meta.setLore(Arrays.asList(text));item.setItemMeta(meta);return item;}
 public Inventory create(UUID viewer,int requestedPage){
  Objects.requireNonNull(viewer);List<AuctionLedger.Claim> own=new ArrayList<>();
  for(AuctionLedger.Claim c:claims.apply(viewer))if(viewer.toString().equals(c.owner)&&c.id!=null)own.add(c);
  int last=own.isEmpty()?0:(own.size()-1)/45;int page=Math.max(0,Math.min(requestedPage,last));View view=new View(this,viewer,page);
  view.inventory=Bukkit.createInventory(view,54,"§2Your claims §8("+(page+1)+"/"+(last+1)+")");
  int start=page*45;for(int i=start;i<Math.min(start+45,own.size());i++){
   AuctionLedger.Claim c=own.get(i);ItemStack icon;
   if(c.item==null){if(c.emeralds<=0)continue;icon=label(Material.EMERALD,"§a"+c.emeralds+" emeralds","§7Click to collect.");}
   else try{if(c.item.length()>6_000_000)continue;icon=ItemStack.deserializeBytes(Base64.getDecoder().decode(c.item));if(icon.getType().isAir())continue;icon=icon.clone();ItemMeta meta=icon.getItemMeta();List<String> lore=meta.hasLore()?new ArrayList<>(meta.getLore()):new ArrayList<>();lore.add("");lore.add("§aClick to collect.");meta.setLore(lore);icon.setItemMeta(meta);}catch(RuntimeException ex){continue;}
   view.entries.put(i-start,c.id);view.inventory.setItem(i-start,icon);
  }
  view.previous=page>0;view.next=page<last;if(view.previous)view.inventory.setItem(45,label(Material.ARROW,"§ePrevious page"));if(view.next)view.inventory.setItem(53,label(Material.ARROW,"§eNext page"));
  return view.inventory;
 }
 public void open(Player p,int page){p.openInventory(create(p.getUniqueId(),page));}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
 public void click(InventoryClickEvent e){
  if(!(e.getView().getTopInventory().getHolder() instanceof View))return;View v=(View)e.getView().getTopInventory().getHolder();if(v.origin!=this)return;boolean denied=e.isCancelled();e.setCancelled(true);
  if(denied||!(e.getWhoClicked() instanceof Player)||!v.viewer.equals(e.getWhoClicked().getUniqueId())||e.getClickedInventory()!=v.inventory||e.getClick()!=ClickType.LEFT)return;
  Player p=(Player)e.getWhoClicked();int slot=e.getRawSlot();String id=v.entries.get(slot);
  if(id!=null){actions.claim(p,id);return;}if(slot==45&&v.previous)open(p,v.page-1);else if(slot==53&&v.next)open(p,v.page+1);
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
 public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof View && ((View)e.getView().getTopInventory().getHolder()).origin==this)e.setCancelled(true);}
}
