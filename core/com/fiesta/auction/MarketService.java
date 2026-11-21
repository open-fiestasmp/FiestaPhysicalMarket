package com.fiesta.auction;

import com.google.gson.Gson;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;

/** Staged inventory integration. Do not expose to players until tested on an isolated server. */
public final class MarketService {
 private final AuctionLedger ledger;private final InventoryJournal journal;private final TransactionCoordinator coordinator;private final Gson gson=new Gson();private final String onlineFeeOwner;
 public MarketService(Path directory,UUID onlineFeeOwner)throws IOException{
  this.onlineFeeOwner=Objects.requireNonNull(onlineFeeOwner).toString();
  ledger=new AuctionLedger(directory.resolve("ledger.json"));journal=new InventoryJournal(directory.resolve("journal"));coordinator=new TransactionCoordinator(journal,new MarketDispatcher(ledger));
 }
 private static String owner(Player player){return player.getUniqueId().toString();}
 private static void requireMainThread()throws IOException{if(!Bukkit.isPrimaryThread())throw new IOException("Market operations must run on the server thread.");}
 private static void requireClearCursor(Player p)throws IOException{ItemStack cursor=p.getItemOnCursor();if(cursor!=null&&!cursor.getType().isAir())throw new IOException("Put away the item on your cursor before trading.");}
 private void requireRecovered(Player p)throws IOException {
  if(journal.pending(owner(p))!=null)throw new IOException("A previous trade needs recovery before another transaction.");
 }
 public InventoryJournal.Recovery recover(Player p)throws IOException{requireMainThread();return coordinator.recover(owner(p),new BukkitInventoryAdapter(p));}
 public boolean pending(Player p)throws IOException{requireMainThread();return journal.pending(owner(p))!=null;}
 public List<String> recoveryStatus()throws IOException{requireMainThread();List<String> result=new ArrayList<>();for(InventoryJournal.Intent i:journal.pendingEntries())result.add(i.player+"  "+i.operation+"  "+i.id);return result;}
 public List<AuctionLedger.Listing> listings(){return ledger.listings();}
 public List<AuctionLedger.Claim> claims(Player p){return ledger.claims(owner(p));}
 public long bankBalanceMilli(Player p){return ledger.bankBalanceMilli(owner(p));}
 public long nextBankFeeWorldTime(){return ledger.nextBankFeeWorldTime();}
 public void initializeBankFeeSchedule(long worldTime,long periodTicks)throws IOException{ledger.initializeBankFeeSchedule(worldTime,periodTicks);}
 public AuctionLedger.BankFeeSettlement settleBankFees(long worldTime,long periodTicks,int percent,String feeOwner)throws IOException{
  requireMainThread();if(journal.hasPending())throw new IOException("Bank fee settlement paused while an interrupted market transaction is recovered.");
  return ledger.settleBankFees(worldTime,periodTicks,percent,feeOwner);
 }
 private static long milliEmeralds(long emeralds)throws IOException{
  if(emeralds<=0)throw new IOException("Amount must be a positive number of emeralds.");
  try{return Math.multiplyExact(emeralds,AuctionLedger.MILLIEMERALDS_PER_EMERALD);}catch(ArithmeticException ex){throw new IOException("Amount is too large.",ex);}
 }
 private void transactBankInventory(Player p,String operation,long amountMilli,ItemStack[] after,String feeRecipient,long priceMilli,long feeMilli)throws IOException{
  requireMainThread();requireClearCursor(p);requireRecovered(p);
  MarketDispatcher.Payload payload=new MarketDispatcher.Payload();payload.amountMilli=amountMilli;payload.feeRecipient=feeRecipient;payload.priceMilli=priceMilli;payload.feeMilli=feeMilli;
  coordinator.execute(owner(p),operation,gson.toJson(payload),BukkitInventoryAdapter.encode(after),new BukkitInventoryAdapter(p));
 }
 public void bankDeposit(Player p,long emeralds)throws IOException{
  long amount=milliEmeralds(emeralds);long current=bankBalanceMilli(p);
  if(current>AuctionLedger.MAX_BANK_MILLIEMERALDS-amount)throw new IOException("That deposit exceeds the bank account limit.");
  ItemStack[] before=p.getInventory().getStorageContents();
  ItemStack[] after=BukkitInventoryAdapter.payPlan(before,emeralds).orElseThrow(()->new IOException("You do not have enough plain emeralds or emerald blocks in your inventory."));
  transactBankInventory(p,"bank-deposit",amount,after,null,0,0);
 }
 public long bankDepositAll(Player p)throws IOException{
  long count=0;for(ItemStack item:p.getInventory().getStorageContents())if(item!=null&&!item.hasItemMeta()){
   if(item.getType()==Material.EMERALD)count=Math.addExact(count,item.getAmount());
   else if(item.getType()==Material.EMERALD_BLOCK)count=Math.addExact(count,Math.multiplyExact((long)item.getAmount(),9L));
  }
  if(count<=0)throw new IOException("You have no plain emeralds or emerald blocks to deposit.");
  bankDeposit(p,count);return count;
 }
 public void bankWithdraw(Player p,long emeralds)throws IOException{
  long amount=milliEmeralds(emeralds);if(bankBalanceMilli(p)<amount)throw new IOException("Your digital bank does not have enough emeralds.");
  ItemStack[] before=p.getInventory().getStorageContents();
  ItemStack[] after=BukkitInventoryAdapter.giveEmeraldPlan(before,emeralds).orElseThrow(()->new IOException("Make room in your inventory before withdrawing."));
  transactBankInventory(p,"bank-withdraw",amount,after,null,0,0);
 }
 public long bankWithdrawAll(Player p)throws IOException{
  long maximum=Math.min(bankBalanceMilli(p)/AuctionLedger.MILLIEMERALDS_PER_EMERALD,36L*64L);
  if(maximum<=0)throw new IOException("Your balance is below one whole physical emerald.");
  ItemStack[] before=p.getInventory().getStorageContents();long low=1,high=maximum,best=0;ItemStack[] plan=null;
  while(low<=high){long mid=low+(high-low)/2;Optional<ItemStack[]> candidate=BukkitInventoryAdapter.giveEmeraldPlan(before,mid);if(candidate.isPresent()){best=mid;plan=candidate.get();low=mid+1;}else high=mid-1;}
  if(best<=0||plan==null)throw new IOException("Make room in your inventory before withdrawing.");
  transactBankInventory(p,"bank-withdraw",milliEmeralds(best),plan,null,0,0);return best;
 }
 public void buyShopItem(Player p,ItemStack item,long priceMilli,long feeMilli,String feeRecipient)throws IOException{
  requireMainThread();requireClearCursor(p);requireRecovered(p);
  if(item==null||item.getType().isAir()||item.getAmount()<=0)throw new IOException("Invalid shop item.");
  long total;try{total=Math.addExact(priceMilli,feeMilli);}catch(ArithmeticException ex){throw new IOException("Shop price is too large.",ex);}
  if(priceMilli<=0||feeMilli<0||bankBalanceMilli(p)<total)throw new IOException("Your digital bank does not have enough emeralds.");
  String feeOwner=bankOwner(feeRecipient);long recipientBalance=ledger.bankBalanceMilli(feeOwner);
  if(recipientBalance>AuctionLedger.MAX_BANK_MILLIEMERALDS-feeMilli)throw new IOException("The shop fee account is full. Staff must resolve this before purchases resume.");
  ItemStack[] before=p.getInventory().getStorageContents();
  ItemStack[] after=BukkitInventoryAdapter.giveItemPlan(before,item).orElseThrow(()->new IOException("Make room in your inventory before purchasing."));
  transactBankInventory(p,"shop-buy",0,after,feeOwner,priceMilli,feeMilli);
 }
 private static String bankOwner(String value)throws IOException{try{return UUID.fromString(Objects.requireNonNull(value)).toString();}catch(IllegalArgumentException|NullPointerException ex){throw new IOException("Invalid shop fee account.",ex);}}
 public void cancel(Player p,String id)throws IOException{
  requireMainThread();if(journal.hasPending())throw new IOException("Trading paused for recovery.");
  AuctionLedger.Listing l=active(id);if(!l.seller.equals(owner(p)))throw new IOException("Only the seller can cancel.");
  if(l.bidder!=null)throw new IOException("An auction with bids cannot be cancelled.");
  ledger.cancel(id,owner(p));
 }
 public String listQuoted(Player p,String house,long price,boolean bid,long durationMillis,String channel,String fingerprint)throws IOException{
  requireMainThread();
  ItemStack item=p.getInventory().getItemInMainHand();
  if(item==null||item.getType().isAir()||!InventoryJournal.fingerprint(item.serializeAsBytes()).equals(fingerprint))throw new IOException("The held item changed; review the listing again.");
  return list(p,house,price,bid,durationMillis,channel);
 }
 public String listQuotedPhysical(Player p,String house,String houseOwner,long price,boolean bid,long durationMillis,String channel,String fingerprint)throws IOException{
  requireMainThread();if(!"local".equals(channel)&&!"barrel".equals(channel))throw new IOException("Invalid physical market");
  ItemStack item=p.getInventory().getItemInMainHand();if(item==null||item.getType().isAir()||!InventoryJournal.fingerprint(item.serializeAsBytes()).equals(fingerprint))throw new IOException("The held item changed; review the listing again.");
  return listInternal(p,house,houseOwner,price,bid,durationMillis,channel);
 }
 public String list(Player p,String house,long price,boolean bid,long durationMillis,String channel)throws IOException{
  return listInternal(p,house,"online".equals(channel)?onlineFeeOwner:house,price,bid,durationMillis,channel);
 }
 private String listInternal(Player p,String house,String feeRecipient,long price,boolean bid,long durationMillis,String channel)throws IOException{
  requireMainThread();
  requireClearCursor(p);
  requireRecovered(p);ItemStack[] contents=p.getInventory().getStorageContents();int slot=p.getInventory().getHeldItemSlot();ItemStack item=contents[slot];
  if(!"barrel".equals(channel)&&!"local".equals(channel)&&!"online".equals(channel))throw new IOException("Invalid market channel.");
  if(house==null||house.isBlank())throw new IOException("Missing market owner.");
  if(feeRecipient==null||feeRecipient.isBlank())throw new IOException("Missing fee recipient.");
  if(item==null||item.getType().isAir())throw new IOException("Hold the item stack you want to list.");
  if(price<=0)throw new IOException("Price must be at least one emerald.");
  if("online".equals(channel))try{AuctionLedger.payable(price);}catch(ArithmeticException ex){throw new IOException("Price is too high.",ex);}
  if(bid&&(durationMillis<60000||durationMillis>7L*24*60*60*1000))throw new IOException("Auction duration must be between one minute and seven days.");
  byte[] itemBytes=item.serializeAsBytes();ItemStack[] after=contents.clone();after[slot]=null;
  MarketDispatcher.Payload payload=new MarketDispatcher.Payload();payload.listing=UUID.randomUUID().toString();payload.house=house;payload.item=Base64.getEncoder().encodeToString(itemBytes);payload.price=price;payload.mode=bid?"bid":"fixed";payload.channel=channel;payload.feeRecipient=feeRecipient;payload.occurredAt=System.currentTimeMillis();payload.end=bid?Math.addExact(payload.occurredAt,durationMillis):0;
  coordinator.execute(owner(p),"create",gson.toJson(payload),BukkitInventoryAdapter.encode(after),new BukkitInventoryAdapter(p));return payload.listing;
 }
 private AuctionLedger.Listing active(String id)throws IOException{
  for(AuctionLedger.Listing l:ledger.listings())if(l.id.equals(id)&&"active".equals(l.status))return l;
  throw new IOException("Listing no longer available.");
 }
 public void buy(Player p,String id)throws IOException{
  requireMainThread();
  requireClearCursor(p);
  requireRecovered(p);AuctionLedger.Listing item=active(id);
  if(!"fixed".equals(item.mode)||item.seller.equals(owner(p)))throw new IOException("You cannot buy this listing.");
  long payment=AuctionLedger.payable(item,item.price);ItemStack[] old=p.getInventory().getStorageContents();ItemStack[] after=BukkitInventoryAdapter.payPlan(old,payment).orElseThrow(()->new IOException("Not enough emeralds or no room for change."));
  MarketDispatcher.Payload payload=new MarketDispatcher.Payload();payload.listing=id;
  coordinator.execute(owner(p),"buy",gson.toJson(payload),BukkitInventoryAdapter.encode(after),new BukkitInventoryAdapter(p));
 }
 public void buyQuoted(Player p,String id,long quotedPrice,long quotedTotal)throws IOException{
  requireMainThread();
  AuctionLedger.Listing l=active(id);
  if(!"fixed".equals(l.mode)||l.price!=quotedPrice||AuctionLedger.payable(l,l.price)!=quotedTotal)throw new IOException("The listing changed; review it again.");
  buy(p,id);
 }
 public void bid(Player p,String id,long amount)throws IOException{
  requireMainThread();
  requireClearCursor(p);
  requireRecovered(p);AuctionLedger.Listing item=active(id);long now=System.currentTimeMillis();
  if(!"bid".equals(item.mode)||now>=item.end||item.seller.equals(owner(p))||amount<item.price||amount<=item.bid)throw new IOException("Bid is not valid for this auction.");
  long payment=AuctionLedger.payable(item,amount);ItemStack[] after=BukkitInventoryAdapter.payPlan(p.getInventory().getStorageContents(),payment).orElseThrow(()->new IOException("Not enough emeralds or no room for change."));
  MarketDispatcher.Payload payload=new MarketDispatcher.Payload();payload.listing=id;payload.price=amount;payload.occurredAt=now;
  coordinator.execute(owner(p),"bid",gson.toJson(payload),BukkitInventoryAdapter.encode(after),new BukkitInventoryAdapter(p));
 }
 public void bidQuoted(Player p,String id,long bid,long quotedTotal)throws IOException{
  requireMainThread();
  AuctionLedger.Listing l=active(id);
  if(!"bid".equals(l.mode)||AuctionLedger.payable(l,bid)!=quotedTotal)throw new IOException("The auction changed; review it again.");
  bid(p,id,bid);
 }
 public void claim(Player p,String id)throws IOException{
  requireMainThread();
  requireClearCursor(p);
  requireRecovered(p);AuctionLedger.Claim claim=null;for(AuctionLedger.Claim c:claims(p))if(c.id.equals(id)){claim=c;break;}
  if(claim==null)throw new IOException("Claim no longer available.");
  ItemStack[] before=p.getInventory().getStorageContents();Optional<ItemStack[]> after;long amount=0;
  if(claim.item!=null){try{after=BukkitInventoryAdapter.giveItemPlan(before,ItemStack.deserializeBytes(Base64.getDecoder().decode(claim.item)));}catch(IllegalArgumentException ex){throw new IOException("Invalid stored item.",ex);}}
  else{
   long lo=1,hi=Math.min(claim.emeralds,36L*64);Optional<ItemStack[]> best=Optional.empty();
   while(lo<=hi){long mid=lo+(hi-lo)/2;Optional<ItemStack[]> candidate=BukkitInventoryAdapter.giveEmeraldPlan(before,mid);if(candidate.isPresent()){amount=mid;best=candidate;lo=mid+1;}else hi=mid-1;}
   after=best;
  }
  ItemStack[] planned=after.orElseThrow(()->new IOException("Make more inventory space before claiming."));
  MarketDispatcher.Payload payload=new MarketDispatcher.Payload();payload.listing=id;payload.claimAmount=amount;
  coordinator.execute(owner(p),"claim",gson.toJson(payload),BukkitInventoryAdapter.encode(planned),new BukkitInventoryAdapter(p));
 }
 public int settleDue()throws IOException{
  requireMainThread();
  if(journal.hasPending())throw new IOException("Auction settlement paused while an interrupted transaction is recovered.");
  int count=0;long now=System.currentTimeMillis();for(AuctionLedger.Listing l:ledger.listings())if("active".equals(l.status)&&"bid".equals(l.mode)&&l.end<=now){ledger.settle(l.id,now);count++;}return count;
 }
 public int closePhysicalMarket(String house,String channel,String owner)throws IOException{requireMainThread();if(journal.hasPending())throw new IOException("Trading paused for recovery.");return ledger.closeHouse(house,channel,owner);}
}
