package com.fiesta.auction;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.plugin.Plugin;
import java.io.IOException;
import java.util.*;

/** Staged fail-closed recovery. Register before market listeners; never bypass AuthMe. */
public final class MarketRecoveryGuard implements Listener {
 private final MarketService market;private final Set<UUID> locked=new HashSet<>();
 private java.util.function.Predicate<Player> verified=p->false;
 public MarketRecoveryGuard(MarketService market){this.market=Objects.requireNonNull(market);}
 public MarketRecoveryGuard(MarketService market,java.util.function.Predicate<Player> authenticatedForTesting){this(market);this.verified=Objects.requireNonNull(authenticatedForTesting);}
 public boolean locked(Player p){return locked.contains(p.getUniqueId());}
 public boolean authorized(Player p){return !locked(p)&&verified.test(p);}
 /** Called on join and immediately after an operation failure. */
 public boolean recoverOrLock(Player p){
  try{
   InventoryJournal.Recovery result=market.recover(p);
   if(result==InventoryJournal.Recovery.CONFLICT||market.pending(p))throw new IOException("Unresolved journal");
   locked.remove(p.getUniqueId());return true;
  }catch(IOException|RuntimeException e){
   locked.add(p.getUniqueId());Bukkit.getLogger().severe("[FiestaMarket] Recovery blocked for "+p.getUniqueId()+"; staff review required ("+e.getClass().getSimpleName()+").");
   p.closeInventory();p.kickPlayer("Your market transaction needs staff review. Please contact staff.");return false;
  }
 }
 /** Lock pending players on join. AuthMe must call authenticated only after successful login. */
 @EventHandler(priority=EventPriority.LOWEST)
 public void join(PlayerJoinEvent e){checkOnJoin(e.getPlayer());}
 public void checkOnJoin(Player player){try{if(market.pending(player)){locked.add(player.getUniqueId());if(verified.test(player))recoverOrLock(player);}else locked.remove(player.getUniqueId());}catch(IOException|RuntimeException ex){locked.add(player.getUniqueId());}}
 public void authenticated(Player p){if(locked(p))recoverOrLock(p);}
 /** Fail closed unless AuthMe's login event and authentication API are available. */
 @SuppressWarnings("unchecked")
 public void registerAuthMe(Plugin host)throws ReflectiveOperationException{
  Plugin auth=Bukkit.getPluginManager().getPlugin("AuthMe");
  if(auth==null||!auth.isEnabled())throw new IllegalStateException("AuthMe must be enabled before the market");
  ClassLoader loader=auth.getClass().getClassLoader();
  Class<?> raw=loader.loadClass("fr.xephi.authme.events.LoginEvent");
  if(!Event.class.isAssignableFrom(raw))throw new IllegalStateException("Invalid AuthMe login event");
  java.lang.reflect.Method getPlayer=raw.getMethod("getPlayer");
  Class<?> api=loader.loadClass("fr.xephi.authme.api.v3.AuthMeApi");
  java.lang.reflect.Method getInstance=api.getMethod("getInstance"),isAuthenticated=api.getMethod("isAuthenticated",Player.class);
  verified=player->{try{return Boolean.TRUE.equals(isAuthenticated.invoke(getInstance.invoke(null),player));}catch(ReflectiveOperationException|RuntimeException ex){return false;}};
  Bukkit.getPluginManager().registerEvent((Class<? extends Event>)raw,this,EventPriority.MONITOR,(listener,event)->{
   try{
    Player player=(Player)getPlayer.invoke(event);
    Bukkit.getScheduler().runTask(host,()->{try{Object instance=getInstance.invoke(null);if(player.isOnline()&&Boolean.TRUE.equals(isAuthenticated.invoke(instance,player)))authenticated(player);}catch(ReflectiveOperationException ex){Bukkit.getLogger().severe("[FiestaMarket] AuthMe verification failed; recovery remains locked.");}});
   }catch(ReflectiveOperationException|RuntimeException ex){Bukkit.getLogger().severe("[FiestaMarket] AuthMe login event could not be checked; recovery remains locked.");}
  },host,true);
 }
 @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=false)
 public void click(InventoryClickEvent e){if(e.getWhoClicked() instanceof Player&&locked((Player)e.getWhoClicked()))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=false)
 public void drag(InventoryDragEvent e){if(e.getWhoClicked() instanceof Player&&locked((Player)e.getWhoClicked()))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=false)
 public void drop(PlayerDropItemEvent e){if(locked(e.getPlayer()))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=false)
 public void pickup(EntityPickupItemEvent e){if(e.getEntity() instanceof Player&&locked((Player)e.getEntity()))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=false)
 public void interact(PlayerInteractEvent e){if(locked(e.getPlayer()))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=false)
 public void swap(PlayerSwapHandItemsEvent e){if(locked(e.getPlayer()))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
 public void damage(EntityDamageEvent e){if(e.getEntity() instanceof Player&&locked((Player)e.getEntity()))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
 public void attack(EntityDamageByEntityEvent e){if(e.getDamager() instanceof Player&&locked((Player)e.getDamager()))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
 public void breakBlock(BlockBreakEvent e){if(locked(e.getPlayer()))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
 public void placeBlock(BlockPlaceEvent e){if(locked(e.getPlayer()))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
 public void consume(PlayerItemConsumeEvent e){if(locked(e.getPlayer()))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
 public void held(PlayerItemHeldEvent e){if(locked(e.getPlayer()))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
 public void interactEntity(PlayerInteractEntityEvent e){if(locked(e.getPlayer()))e.setCancelled(true);}
 @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=false)
 public void command(PlayerCommandPreprocessEvent e){if(locked(e.getPlayer())){String command=e.getMessage().trim().split("\\s+")[0].toLowerCase(Locale.ROOT);if(!Set.of("/login","/log","/l","/register","/reg","/email","/captcha","/2fa","/totp").contains(command))e.setCancelled(true);}}
 // Reapply the lock after ordinary-priority listeners as well as blocking early.
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false) public void clickFinal(InventoryClickEvent e){click(e);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false) public void dragFinal(InventoryDragEvent e){drag(e);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false) public void dropFinal(PlayerDropItemEvent e){drop(e);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false) public void pickupFinal(EntityPickupItemEvent e){pickup(e);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false) public void interactFinal(PlayerInteractEvent e){interact(e);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false) public void swapFinal(PlayerSwapHandItemsEvent e){swap(e);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false) public void commandFinal(PlayerCommandPreprocessEvent e){command(e);}
}
