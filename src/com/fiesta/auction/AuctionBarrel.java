package com.fiesta.auction;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.player.*;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.RegisteredListener;
import java.util.*;

public final class AuctionBarrel extends PlaceholderExpansion implements Listener {
 private NamespacedKey ownerKey;
 public String getIdentifier(){return "fiestaauction";}
 public String getAuthor(){return "Fiesta";}
 public String getVersion(){return "0.1.0";}
 public boolean persist(){return true;}
 @Override public boolean register(){
  if(!super.register())return false;
  ownerKey=new NamespacedKey(getPlaceholderAPI(),"fiesta_auction_owner");
  for(HandlerList h:HandlerList.getHandlerLists())for(RegisteredListener l:h.getRegisteredListeners())
   if(l.getListener().getClass().getName().equals(AuctionBarrel.class.getName()))h.unregister(l);
  Bukkit.getPluginManager().registerEvents(this,getPlaceholderAPI());
  Bukkit.getLogger().info("[FiestaAuction] Placeable auction barrel foundation enabled; trading not yet enabled.");return true;
 }
 @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true)
 public void command(PlayerCommandPreprocessEvent event){
  String raw=event.getMessage().trim();String[] args=raw.substring(1).split("\\s+");String cmd=args[0].toLowerCase(Locale.ROOT);
  if(!cmd.equals("ah")&&!cmd.equals("auction")&&!cmd.equals("auctionhouse"))return;
  event.setCancelled(true);Player p=event.getPlayer();
  if(args.length==2&&args[1].equalsIgnoreCase("create")){
   ItemStack in=p.getInventory().getItemInMainHand();
   if(in.getType()!=Material.BARREL||in.getAmount()!=1||in.hasItemMeta()){
    p.sendMessage("§eHold exactly one plain barrel, then use §f/ah create§e.");return;
   }
   ItemMeta meta=in.getItemMeta();meta.setDisplayName("§aAuction House Barrel");
   meta.setLore(Arrays.asList("§7Owned by "+p.getName(),"§7Place near your home to mark your auction house.","§7Trading is being prepared."));
   meta.getPersistentDataContainer().set(ownerKey,PersistentDataType.STRING,p.getUniqueId().toString());
   in.setItemMeta(meta);p.getInventory().setItemInMainHand(in);
   p.sendMessage("§aAuction barrel created! Place it where you want your house.");return;
  }
  p.sendMessage("§eThe emerald auction market is being built. Hold one barrel and use §f/ah create §eto prepare your house.");
 }
 @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)
 public void place(BlockPlaceEvent event){
  ItemMeta meta=event.getItemInHand().getItemMeta();if(meta==null)return;
  String id=meta.getPersistentDataContainer().get(ownerKey,PersistentDataType.STRING);if(id==null)return;
  if(!id.equals(event.getPlayer().getUniqueId().toString())){event.setCancelled(true);event.getPlayer().sendMessage("§cOnly its owner can place this auction barrel.");return;}
  if(event.getBlockPlaced().getType()!=Material.BARREL || !(event.getBlockPlaced().getState() instanceof TileState)){
   event.setCancelled(true);event.getPlayer().sendMessage("§cCould not create the auction barrel safely.");return;
  }
  TileState state=(TileState)event.getBlockPlaced().getState();state.getPersistentDataContainer().set(ownerKey,PersistentDataType.STRING,id);
  if(!state.update(true,false)){event.setCancelled(true);event.getPlayer().sendMessage("§cCould not save the auction barrel.");return;}
  event.getPlayer().sendMessage("§aAuction house barrel placed. Trading is coming soon.");
 }
 @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)
 public void interact(PlayerInteractEvent event){
  if(event.getAction()!=Action.RIGHT_CLICK_BLOCK)return;Block b=event.getClickedBlock();
  if(b==null||b.getType()!=Material.BARREL||!(b.getState() instanceof TileState))return;
  String owner=((TileState)b.getState()).getPersistentDataContainer().get(ownerKey,PersistentDataType.STRING);if(owner==null)return;
  event.setCancelled(true);OfflinePlayer p;
  try{p=Bukkit.getOfflinePlayer(UUID.fromString(owner));}catch(IllegalArgumentException ex){event.getPlayer().sendMessage("§cInvalid auction barrel owner.");return;}
  event.getPlayer().sendMessage("§a"+(p.getName()!=null?p.getName():"Player")+"'s auction house §7— trading is being built.");
 }
 private String owner(Block block){
  if(block==null||block.getType()!=Material.BARREL||!(block.getState() instanceof TileState))return null;
  return ((TileState)block.getState()).getPersistentDataContainer().get(ownerKey,PersistentDataType.STRING);
 }
 @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)
 public void breakBlock(BlockBreakEvent event){
  String id=owner(event.getBlock());
  if(id!=null&&!id.equals(event.getPlayer().getUniqueId().toString())){
   event.setCancelled(true);event.getPlayer().sendMessage("§cOnly the owner can break this auction barrel.");
  }
 }
 @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)
 public void explode(EntityExplodeEvent event){event.blockList().removeIf(b->owner(b)!=null);}
 @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)
 public void explodeBlock(BlockExplodeEvent event){event.blockList().removeIf(b->owner(b)!=null);}
 @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)
 public void pistonExtend(BlockPistonExtendEvent event){if(event.getBlocks().stream().anyMatch(b->owner(b)!=null))event.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)
 public void pistonRetract(BlockPistonRetractEvent event){if(event.getBlocks().stream().anyMatch(b->owner(b)!=null))event.setCancelled(true);}
 private boolean auctionInventory(Inventory inventory){
  return inventory.getLocation()!=null&&owner(inventory.getLocation().getBlock())!=null;
 }
 @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)
 public void moveItem(InventoryMoveItemEvent event){
  if(auctionInventory(event.getSource())||auctionInventory(event.getDestination()))event.setCancelled(true);
 }
}
