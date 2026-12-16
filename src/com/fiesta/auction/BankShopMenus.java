package com.fiesta.auction;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.block.Action;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.util.*;

/** Bank controls and a confirmation-based, emerald-funded static shop. */
public final class BankShopMenus implements Listener {
 private static final int PAGE_SIZE=28;
 private final Plugin plugin;
 private final MarketService market;
 private final MarketRecoveryGuard recovery;
 private final ShopCatalog catalog;
 private final int shopFeePercent;
 private final NamespacedKey claimShovelKey;
 public BankShopMenus(Plugin plugin,MarketService market,MarketRecoveryGuard recovery,ShopCatalog catalog,int shopFeePercent){
  this.plugin=Objects.requireNonNull(plugin);this.market=Objects.requireNonNull(market);this.recovery=Objects.requireNonNull(recovery);this.catalog=Objects.requireNonNull(catalog);
  this.claimShovelKey=new NamespacedKey(plugin,"claim_shovel");
  if(shopFeePercent<0||shopFeePercent>100)throw new IllegalArgumentException("Shop fee must be 0-100 percent");this.shopFeePercent=shopFeePercent;
 }
 public void register(){Bukkit.getPluginManager().registerEvents(this,plugin);}
 private boolean ready(Player player){if(!recovery.authorized(player)){player.closeInventory();player.sendMessage("§cAuthenticate before using the bank or shop.");return false;}return true;}
 private Inventory create(MarketUiHolder holder,int size,String title){Inventory inventory=Bukkit.createInventory(holder,size,title);holder.inventory(inventory);return inventory;}
 private ItemStack button(Material material,String name,String... lore){ItemStack stack=new ItemStack(material);ItemMeta meta=stack.getItemMeta();meta.setDisplayName(name);meta.setLore(Arrays.asList(lore));stack.setItemMeta(meta);return stack;}
 private void fill(Inventory inventory){ItemStack pane=button(Material.GRAY_STAINED_GLASS_PANE," ");for(int i=0;i<inventory.getSize();i++)inventory.setItem(i,pane);}
 private void fillShop(Inventory inventory){
  ItemStack border=button(Material.BLACK_STAINED_GLASS_PANE," ");
  for(int i=0;i<inventory.getSize();i++)inventory.setItem(i,border);
 }
 private ItemStack shopItem(ShopCatalog.Entry entry){ItemStack stack=entry.createItem();if("claim_shovel".equals(entry.id)){ItemMeta meta=stack.getItemMeta();meta.setDisplayName("§aClaim Shovel");meta.setLore(List.of("§7Right-click to claim this chunk.","§7Your normal claim limit still applies."));meta.getPersistentDataContainer().set(claimShovelKey,PersistentDataType.BYTE,(byte)1);stack.setItemMeta(meta);}return stack;}
 private ItemStack product(ShopCatalog.Entry entry){ItemStack stack=shopItem(entry);ItemMeta meta=stack.getItemMeta();List<String> lore=new ArrayList<>();if(meta.hasLore()&&meta.getLore()!=null)lore.addAll(meta.getLore());lore.add("§8"+entry.category);lore.add("");lore.add("§7Price: §a"+EmeraldAmount.format(entry.priceMilli())+" emeralds");lore.add("§7Shop fee ("+shopFeePercent+"%): §e"+EmeraldAmount.format(entry.feeMilli(shopFeePercent))+" emeralds");lore.add("§7Total: §6"+EmeraldAmount.format(entry.priceMilli()+entry.feeMilli(shopFeePercent))+" emeralds");lore.add("");lore.add("§eClick to review purchase");meta.setLore(lore);stack.setItemMeta(meta);return stack;}
 public void openBank(Player player){if(!ready(player))return;MarketUiHolder holder=new MarketUiHolder("bank",0,null);Inventory inventory=create(holder,27,"Fiesta Emerald Bank");fill(inventory);long balance=market.bankBalanceMilli(player);int percent=plugin.getConfig().getInt("bank-monthly-fee-percent",1);long next=market.nextBankFeeWorldTime();long now=mainWorldTime();long ticks=next<=0?30L*24000L:Math.max(0,next-now);
  inventory.setItem(11,button(Material.EMERALD,"§aDeposit physical emeralds","§7Deposit all plain emeralds and emerald blocks","§7from your inventory.","","§eClick to deposit all","§7Or use /bank deposit <amount|all>"));
  inventory.setItem(13,button(Material.BARREL,"§6Digital bank balance","§7Balance: §a"+EmeraldAmount.format(balance)+" emeralds","§7Monthly fee: §e"+percent+"% every 30 Minecraft days","§7Next fee in about §f"+(ticks/24000)+" Minecraft days","","§7Use /bank balance for your exact balance."));
  inventory.setItem(15,button(Material.CHEST,"§bWithdraw physical emeralds","§7Withdraw as many whole emeralds as fit","§7in your inventory.","","§eClick to withdraw all possible","§7Or use /bank withdraw <amount|all>"));
  inventory.setItem(22,button(Material.BARRIER,"§cClose"));player.openInventory(inventory);
 }
 private long mainWorldTime(){org.bukkit.World world=Bukkit.getWorlds().stream().filter(w->w.getEnvironment()==org.bukkit.World.Environment.NORMAL).findFirst().orElse(Bukkit.getWorlds().get(0));return world.getFullTime();}
 public void openShop(Player player,int requestedPage){if(!ready(player))return;int pageCount=Math.max(1,(catalog.entries().size()+PAGE_SIZE-1)/PAGE_SIZE);int page=Math.max(0,Math.min(requestedPage,pageCount-1));MarketUiHolder holder=new MarketUiHolder("shop",page,null);Inventory inventory=create(holder,54,"Fiesta Emerald Shop "+(page+1)+"/"+pageCount);fillShop(inventory);
  int[] slots={10,11,12,13,14,15,16,19,20,21,22,23,24,25,28,29,30,31,32,33,34,37,38,39,40,41,42,43};
  int start=page*PAGE_SIZE;for(int i=0;i<PAGE_SIZE&&start+i<catalog.entries().size();i++){ShopCatalog.Entry entry=catalog.entries().get(start+i);inventory.setItem(slots[i],product(entry));holder.entries.put(slots[i],entry.id);}
  inventory.setItem(4,button(Material.EMERALD,"§aBank balance: "+EmeraldAmount.format(market.bankBalanceMilli(player)),"§7Your digital emerald balance.","§7Shop fee: "+shopFeePercent+"% (added to the listed price)","","§eClick to open your bank"));
  if(page>0)inventory.setItem(47,button(Material.ARROW,"§ePrevious page"));
  inventory.setItem(49,button(Material.BARRIER,"§cClose","§7Page "+(page+1)+" of "+pageCount));
  if(page+1<pageCount)inventory.setItem(51,button(Material.ARROW,"§eNext page"));
  player.openInventory(inventory);
 }
 private void openConfirm(Player player,ShopCatalog.Entry entry,int page){MarketUiHolder holder=new MarketUiHolder("shop-confirm",page,entry.id);Inventory inventory=create(holder,27,"Confirm shop purchase");fill(inventory);ItemStack display=shopItem(entry);ItemMeta meta=display.getItemMeta();meta.setDisplayName("§f"+entry.amount+"x "+itemName(entry));meta.setLore("claim_shovel".equals(entry.id)?List.of("§7Right-click to claim this chunk.","§7Your normal claim limit still applies."):List.of("§7Category: "+entry.category,"§7Item amount: "+entry.amount));display.setItemMeta(meta);inventory.setItem(13,display);inventory.setItem(11,button(Material.BARRIER,"§cBack to shop"));inventory.setItem(15,button(Material.LIME_CONCRETE,"§aConfirm purchase","§7Price: §f"+EmeraldAmount.format(entry.priceMilli()),"§7Fee: §e"+EmeraldAmount.format(entry.feeMilli(shopFeePercent)),"§7Total: §6"+EmeraldAmount.format(entry.priceMilli()+entry.feeMilli(shopFeePercent))+" emeralds","","§eClick to buy"));inventory.setItem(22,button(Material.BOOK,"§6Your bank","§7Balance: §a"+EmeraldAmount.format(market.bankBalanceMilli(player))+" emeralds"));player.openInventory(inventory);}
 private static String pretty(Material material){String[] words=material.name().toLowerCase(Locale.ROOT).split("_");StringBuilder out=new StringBuilder();for(String word:words){if(out.length()>0)out.append(' ');out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));}return out.toString();}
 private static String itemName(ShopCatalog.Entry entry){return "claim_shovel".equals(entry.id)?"Claim Shovel":pretty(entry.material);}
 private void operation(Player player,Work work,String success){if(!ready(player))return;try{work.run();player.closeInventory();player.sendMessage("§a"+success);}catch(IOException|RuntimeException ex){try{if(market.pending(player)){recovery.recoverOrLock(player);return;}}catch(IOException ignored){}player.closeInventory();String message=ex.getMessage();player.sendMessage("§c"+(message==null?"Transaction failed safely.":message));Bukkit.getLogger().warning("[FiestaMarket] Bank/shop operation failed for "+player.getUniqueId()+": "+ex.getClass().getSimpleName());}}
 private interface Work{void run()throws IOException;}
 // DeluxeMenus also registers /shop. Route it before that plugin opens its old menu.
 @EventHandler(priority=EventPriority.LOW,ignoreCancelled=true)
 public void shopCommand(PlayerCommandPreprocessEvent event){
  String command=event.getMessage().substring(1);
  String[] parts=command.split("\\s+",2);
  if(!parts[0].equalsIgnoreCase("shop"))return;
  event.setCancelled(true);
  Bukkit.dispatchCommand(event.getPlayer(),"fiestashop"+(parts.length==2?" "+parts[1]:""));
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
 public void click(InventoryClickEvent event){if(!(event.getWhoClicked() instanceof Player))return;Player player=(Player)event.getWhoClicked();if(!(event.getView().getTopInventory().getHolder() instanceof MarketUiHolder))return;event.setCancelled(true);MarketUiHolder holder=(MarketUiHolder)event.getView().getTopInventory().getHolder();if(event.getClickedInventory()!=event.getView().getTopInventory()||event.getRawSlot()<0||event.getRawSlot()>=event.getView().getTopInventory().getSize())return;if(!recovery.authorized(player)){player.closeInventory();return;}int slot=event.getRawSlot();
  if("bank".equals(holder.kind)){if(slot==11)operation(player,()->market.bankDepositAll(player),"Deposit complete.");else if(slot==15)operation(player,()->market.bankWithdrawAll(player),"Withdrawal complete.");return;}
  if("shop".equals(holder.kind)){if(slot==47)openShop(player,holder.page-1);else if(slot==51)openShop(player,holder.page+1);else if(slot==4)openBank(player);else if(slot==49)player.closeInventory();else{String id=holder.entries.get(slot);ShopCatalog.Entry entry=id==null?null:catalog.get(id);if(entry!=null)openConfirm(player,entry,holder.page);}return;}
  if("shop-confirm".equals(holder.kind)){if(slot==11)openShop(player,holder.page);else if(slot==22)openBank(player);else if(slot==15){ShopCatalog.Entry entry=catalog.get(holder.itemId);if(entry==null){player.closeInventory();player.sendMessage("§cThat shop item is no longer available.");return;}ItemStack item=shopItem(entry);long price=entry.priceMilli(),fee=entry.feeMilli(shopFeePercent);String owner=plugin.getConfig().getString("shop-fee-owner",plugin.getConfig().getString("online-fee-owner"));operation(player,()->market.buyShopItem(player,item,price,fee,owner),"Purchase complete. "+entry.amount+"x "+itemName(entry)+" added to your inventory.");}}
 }
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
 public void useClaimShovel(PlayerInteractEvent event){if(event.getHand()!=EquipmentSlot.HAND||(event.getAction()!=Action.RIGHT_CLICK_AIR&&event.getAction()!=Action.RIGHT_CLICK_BLOCK))return;ItemStack item=event.getItem();if(item==null||item.getType()!=Material.GOLDEN_SHOVEL||!item.hasItemMeta())return;Byte marker=item.getItemMeta().getPersistentDataContainer().get(claimShovelKey,PersistentDataType.BYTE);if(marker==null||marker!=1)return;event.setCancelled(true);Player player=event.getPlayer();if(!recovery.authorized(player)){player.sendMessage("§cAuthenticate before using the claim shovel.");return;}player.performCommand("claim");}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
 public void drag(InventoryDragEvent event){if(event.getView().getTopInventory().getHolder() instanceof MarketUiHolder)event.setCancelled(true);}
}
