package com.fiesta.auction;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import java.util.*;

/** Staged price selector; confirmation must validate the held item and market again. */
public final class ListingPriceMenu implements Listener {
 public interface Actions{void quote(Player p,String channel,String mode,String house,long price,long duration);void cancel(Player p);}
 private final Actions actions;
 public ListingPriceMenu(Actions actions){this.actions=Objects.requireNonNull(actions);}
 public static final class View implements InventoryHolder{
  final Object origin;
  final UUID viewer;final String channel,mode,house;final long price,duration;boolean consumed;Inventory inventory;
  View(Object origin,UUID viewer,String channel,String mode,String house,long price,long duration){this.origin=origin;this.viewer=viewer;this.channel=channel;this.mode=mode;this.house=house;this.price=price;this.duration=duration;}
  public Inventory getInventory(){return inventory;}
 }
 private static ItemStack button(Material m,String name,String... lore){ItemStack i=new ItemStack(m);ItemMeta meta=i.getItemMeta();meta.setDisplayName(name);meta.setLore(Arrays.asList(lore));i.setItemMeta(meta);return i;}
 public Inventory create(UUID id,String channel,String mode,String house,long price,long duration){
  if(!Set.of("online","local","barrel").contains(channel)||!Set.of("fixed","bid").contains(mode)||house==null||house.isBlank()||price<=0||(duration!=3600000L&&duration!=86400000L))throw new IllegalArgumentException("Invalid price selection");
  View v=new View(this,id,channel,mode,house,price,duration);v.inventory=Bukkit.createInventory(v,27,"§2Set listing price");
  v.inventory.setItem(10,button(Material.RED_STAINED_GLASS_PANE,"§cSubtract 1"));v.inventory.setItem(11,button(Material.RED_STAINED_GLASS_PANE,"§cSubtract 10"));
  v.inventory.setItem(13,button(Material.EMERALD,"§a"+price+" emeralds","§7Choose a price then continue."));
  v.inventory.setItem(15,button(Material.LIME_STAINED_GLASS_PANE,"§aAdd 1"));v.inventory.setItem(16,button(Material.LIME_STAINED_GLASS_PANE,"§aAdd 10"));v.inventory.setItem(17,button(Material.EMERALD_BLOCK,"§aAdd 64"));
  if("bid".equals(mode))v.inventory.setItem(22,button(Material.CLOCK,"§eDuration: "+(duration==3600000L?"1 hour":"1 day"),"§7Click to change."));
  v.inventory.setItem(20,button(Material.BARRIER,"§cCancel"));v.inventory.setItem(24,button(Material.LIME_CONCRETE,"§aContinue"));return v.inventory;
 }
 public void open(Player p,String channel,String mode,String house,long price,long duration){p.openInventory(create(p.getUniqueId(),channel,mode,house,price,duration));}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)public void click(InventoryClickEvent e){
  if(!(e.getView().getTopInventory().getHolder() instanceof View))return;View v=(View)e.getView().getTopInventory().getHolder();if(v.origin!=this)return;boolean denied=e.isCancelled();e.setCancelled(true);
  if(denied||v.consumed||!(e.getWhoClicked() instanceof Player)||!v.viewer.equals(e.getWhoClicked().getUniqueId())||e.getClickedInventory()!=v.inventory||e.getClick()!=ClickType.LEFT)return;
  Player p=(Player)e.getWhoClicked();int slot=e.getRawSlot();if(slot==20){v.consumed=true;actions.cancel(p);return;}if(slot==24){v.consumed=true;actions.quote(p,v.channel,v.mode,v.house,v.price,v.duration);return;}
  long delta=slot==10?-1:slot==11?-10:slot==15?1:slot==16?10:slot==17?64:0;long duration=v.duration;if(slot==22&&"bid".equals(v.mode))duration=v.duration==3600000L?86400000L:3600000L;else if(delta==0)return;
  try{long price=Math.max(1,Math.addExact(v.price,delta));v.consumed=true;open(p,v.channel,v.mode,v.house,price,duration);}catch(IllegalArgumentException|ArithmeticException ex){p.sendMessage("§cPrice cannot be changed further.");}
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof View && ((View)e.getView().getTopInventory().getHolder()).origin==this)e.setCancelled(true);}
}
