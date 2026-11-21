package com.fiesta.auction;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.RegisteredListener;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.*;

/** Fiesta's physical emerald market, digital bank, and static emerald shop. */
public final class FiestaMarketPlugin extends JavaPlugin {
 private static final long TICKS_PER_MINECRAFT_DAY=24_000L;
 private MarketService market;
 private MarketRecoveryGuard recovery;
 private OnlineMarketGui online;
 private PhysicalMarketGui physical;
 private BankShopMenus bankShop;
 private World overworld;
 private long bankFeePeriodTicks;
 private int bankFeePercent;
 private String bankFeeOwner;
 private boolean reportedSettlementError;
 private boolean reportedBankFeeError;

 @Override public void onEnable(){
  saveDefaultConfig();
  saveResource("shop.yml",false);
  if(!getConfig().getBoolean("market-enabled",false)){getLogger().info("Market disabled; new bank/shop features are staged but inactive.");return;}
  try{
   for(HandlerList h:HandlerList.getHandlerLists())for(RegisteredListener l:h.getRegisteredListeners())if(l.getListener().getClass().getName().equals("com.fiesta.auction.AuctionBarrel"))throw new IllegalStateException("Legacy auction expansion is still active");
   UUID owner=UUID.fromString(Objects.requireNonNull(getConfig().getString("online-fee-owner"),"online-fee-owner must be configured"));
   bankFeeOwner=UUID.fromString(Objects.requireNonNull(getConfig().getString("shop-fee-owner",owner.toString()),"shop-fee-owner must be a UUID")).toString();
   bankFeePercent=getConfig().getInt("bank-monthly-fee-percent",1);
   if(bankFeePercent<1||bankFeePercent>5)throw new IllegalStateException("bank-monthly-fee-percent must be between 1 and 5");
   int feeDays=getConfig().getInt("bank-monthly-period-days",30);
   if(feeDays!=30)throw new IllegalStateException("bank-monthly-period-days must be 30 Minecraft days");
   bankFeePeriodTicks=Math.multiplyExact((long)feeDays,TICKS_PER_MINECRAFT_DAY);
   int shopFeePercent=getConfig().getInt("shop-fee-percent",20);
   if(shopFeePercent<0||shopFeePercent>100)throw new IllegalStateException("shop-fee-percent must be between 0 and 100");
   overworld=Bukkit.getWorlds().stream().filter(w->w.getEnvironment()==World.Environment.NORMAL).findFirst().orElseThrow(()->new IllegalStateException("Overworld is not loaded"));

   org.bukkit.plugin.Plugin papi=Bukkit.getPluginManager().getPlugin("PlaceholderAPI");if(papi==null||!papi.isEnabled())throw new IllegalStateException("PlaceholderAPI unavailable");
   if(LegacyExpansionCheck.present(papi.getDataFolder().toPath().resolve("expansions")))throw new IllegalStateException("Legacy auction expansion file is still installed");
   market=new MarketService(getDataFolder().toPath().resolve("market"),owner);
   market.initializeBankFeeSchedule(overworld.getFullTime(),bankFeePeriodTicks);
   recovery=new MarketRecoveryGuard(market);recovery.registerAuthMe(this);
   online=new OnlineMarketGui(market,recovery);
   physical=new PhysicalMarketGui(market,recovery,new NamespacedKey(papi,"fiesta_auction_owner"),new NamespacedKey(papi,"fiesta_shop_owner"));
   ShopCatalog catalog=ShopCatalog.load(getDataFolder().toPath().resolve("shop.yml"));
   bankShop=new BankShopMenus(this,market,recovery,catalog,shopFeePercent);
   online.registerForTesting(this);physical.registerForTesting(this);bankShop.register();
   for(Player player:Bukkit.getOnlinePlayers())recovery.checkOnJoin(player);
   Bukkit.getScheduler().runTaskTimer(this,this::settleScheduledWork,100L,100L);
   getLogger().info("Emerald bank ready: "+bankFeePercent+"% per 30 Minecraft days; shop has "+catalog.entries().size()+" buy-only entries.");
  }catch(Exception e){getLogger().severe("Market and bank disabled during safety checks: "+e.getMessage());Bukkit.getPluginManager().disablePlugin(this);}
 }

 private void settleScheduledWork(){
  if(market==null)return;
  try{market.settleDue();reportedSettlementError=false;}
  catch(IOException|RuntimeException ex){if(!reportedSettlementError){getLogger().severe("Auction settlement paused: "+ex.getClass().getSimpleName());reportedSettlementError=true;}}
  try{
   AuctionLedger.BankFeeSettlement settlement=market.settleBankFees(overworld.getFullTime(),bankFeePeriodTicks,bankFeePercent,bankFeeOwner);
   reportedBankFeeError=false;
   if(settlement.periods>0){
    long total=settlement.totalFeesMilli();
    getLogger().info("Bank charged "+EmeraldAmount.format(total)+" emeralds across "+settlement.periods+" Minecraft-month period(s).");
    for(Map.Entry<String,Long> entry:settlement.feesMilli.entrySet())if(entry.getValue()>0)try{
     Player player=Bukkit.getPlayer(UUID.fromString(entry.getKey()));
     if(player!=null)player.sendMessage("§eDigital bank fee: §6"+EmeraldAmount.format(entry.getValue())+" emeralds§e charged for "+settlement.periods+" completed Minecraft-month period(s).");
    }catch(IllegalArgumentException ignored){}
   }
  }catch(IOException|RuntimeException ex){if(!reportedBankFeeError){getLogger().severe("Bank fee settlement paused: "+ex.getClass().getSimpleName());reportedBankFeeError=true;}}
 }

 @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
  String name=command.getName().toLowerCase(Locale.ROOT);
  if("fiestamarket".equals(name)){
   if(market==null){sender.sendMessage("Market is disabled.");return true;}
   if(args.length>=1&&(args[0].equalsIgnoreCase("mine")||args[0].equalsIgnoreCase("cancel"))){
    if(!(sender instanceof Player)||!recovery.authorized((Player)sender)){sender.sendMessage("Authenticate before using the market.");return true;}Player player=(Player)sender;
    if(args[0].equalsIgnoreCase("mine")&&args.length==1){int count=0;for(AuctionLedger.Listing l:market.listings())if("active".equals(l.status)&&player.getUniqueId().toString().equals(l.seller)){sender.sendMessage(l.id+"  "+l.channel+"  "+l.mode+"  "+l.price+" emeralds");count++;}if(count==0)sender.sendMessage("You have no active listings.");return true;}
    if(args[0].equalsIgnoreCase("cancel")&&args.length==2){try{market.cancel(player,args[1]);sender.sendMessage("Listing cancelled. Collect your item from claims.");}catch(IOException|RuntimeException ex){sender.sendMessage("Cancellation interrupted. Auctions with bids cannot be cancelled; check your listings and claims.");}return true;}
    sender.sendMessage("Use /fiestamarket mine or /fiestamarket cancel <listing-id>.");return true;
   }
   if(args.length!=1||!args[0].equalsIgnoreCase("status")){sender.sendMessage("Use /fiestamarket mine or /fiestamarket cancel <listing-id>.");return true;}
   if(!sender.hasPermission("fiestamarket.admin")){sender.sendMessage("You do not have permission.");return true;}
   try{List<String> pending=market.recoveryStatus();sender.sendMessage("Pending recovery entries: "+pending.size());for(String row:pending)sender.sendMessage(row);}
   catch(IOException|RuntimeException ex){sender.sendMessage("Recovery status unavailable; inspect server logs.");getLogger().severe("Cannot inspect recovery journal: "+ex.getClass().getSimpleName());}return true;
  }
  if(!(sender instanceof Player)){sender.sendMessage("Players only.");return true;}Player player=(Player)sender;
  if(market==null||recovery==null||!recovery.authorized(player)){player.sendMessage("§cThe bank or market is unavailable, or you need to authenticate.");return true;}
  if("fiestabank".equals(name)){handleBank(player,args);return true;}
  if("fiestashop".equals(name)){
   try{
    if(args.length==0){bankShop.openShop(player,0);return true;}
    if(args.length==1&&args[0].equalsIgnoreCase("create")){physical.makeShop(player);player.sendMessage("§aShop barrel created. Place it to open your player shop.");return true;}
    if(args.length==1&&(args[0].equalsIgnoreCase("market")||args[0].equalsIgnoreCase("listings"))){online.openShop(player);return true;}
    player.sendMessage("§eUse /shop, /shop market, or hold one plain barrel and use /shop create.");
   }catch(IOException|RuntimeException ex){player.sendMessage("§cCould not create that shop barrel. Hold exactly one plain barrel.");}
   return true;
  }
  if("fiestalistings".equals(name)){online.openShop(player);return true;}
  if("fiestaah".equals(name)){
   try{if(args.length==0)online.openAuctions(player);else if(args.length==1&&args[0].equalsIgnoreCase("create")){physical.makeAuction(player);player.sendMessage("§aAuction barrel created. Place it to open your house.");}else player.sendMessage("§eUse /ah or hold one plain barrel and use /ah create.");}
   catch(IOException|RuntimeException ex){player.sendMessage("§cCould not create that auction barrel. Hold exactly one plain barrel.");}
   return true;
  }
  if("fiestaclaims".equals(name)){online.openClaims(player);return true;}
  return false;
 }

 private void handleBank(Player player,String[] args){
  if(args.length==0){bankShop.openBank(player);return;}
  if(args.length==1&&args[0].equalsIgnoreCase("balance")){player.sendMessage("§6Digital bank balance: §a"+EmeraldAmount.format(market.bankBalanceMilli(player))+" emeralds");return;}
  if(args.length!=2||(!args[0].equalsIgnoreCase("deposit")&&!args[0].equalsIgnoreCase("withdraw"))){player.sendMessage("§eUse /bank, /bank balance, /bank deposit <amount|all>, or /bank withdraw <amount|all>.");return;}
  boolean deposit=args[0].equalsIgnoreCase("deposit");
  try{
   long amount;
   if(args[1].equalsIgnoreCase("all"))amount=deposit?market.bankDepositAll(player):market.bankWithdrawAll(player);
   else{
    long emeralds=Long.parseLong(args[1]);if(emeralds<=0)throw new IOException("Amount must be a positive whole number of emeralds.");
    if(deposit)market.bankDeposit(player,emeralds);else market.bankWithdraw(player,emeralds);amount=emeralds;
   }
   player.sendMessage("§a"+(deposit?"Deposited ":"Withdrew ")+amount+" physical emeralds. Digital balance: §e"+EmeraldAmount.format(market.bankBalanceMilli(player)));
  }catch(NumberFormatException ex){player.sendMessage("§cEnter a whole number of emeralds or use all.");}
   catch(IOException|RuntimeException ex){player.sendMessage("§c"+(ex.getMessage()==null?"Bank transaction failed safely.":ex.getMessage()));if(recovery!=null)try{if(market.pending(player))recovery.recoverOrLock(player);}catch(IOException ignored){}}
 }
}
