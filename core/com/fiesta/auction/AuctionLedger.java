package com.fiesta.auction;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Persistent auction bookkeeping. Callers must separately handle physical-item escrow. */
public final class AuctionLedger {
 public static final long MILLIEMERALDS_PER_EMERALD=1000L;
 public static final long MAX_BANK_MILLIEMERALDS=9_000_000_000_000_000L;
 public static final class Listing {
  public String id,house,seller,item,mode,bidder,channel,feeRecipient; public long price,bid,end; public String status;
 }
 public static final class Claim {public String id,owner,item,reason;public long emeralds;}
 public static final class State {
  public Map<String,Listing> listings=new LinkedHashMap<>();
  public Map<String,Claim> claims=new LinkedHashMap<>();
  public Set<String> processed=new HashSet<>();
  /** Bank amounts are stored in 0.001 emerald units so the shop's 20% fee is exact. */
  public Map<String,Long> bankMilliBalances=new LinkedHashMap<>();
  /** Sub-milliemerald fee carry, in hundredths of a milliemerald. */
  public Map<String,Long> bankFeeRemainders=new LinkedHashMap<>();
  public long nextBankFeeWorldTime;
 }
 public static final class BankFeeSettlement {
  public final boolean scheduleInitialized;public final long periods;public final Map<String,Long> feesMilli;
  private BankFeeSettlement(boolean initialized,long periods,Map<String,Long> fees){this.scheduleInitialized=initialized;this.periods=periods;this.feesMilli=Collections.unmodifiableMap(new LinkedHashMap<>(fees));}
  public long totalFeesMilli(){long total=0;for(long fee:feesMilli.values())total=Math.addExact(total,fee);return total;}
 }
 private State state; private final Path path;private final Gson gson=new Gson();
 public AuctionLedger(Path p)throws IOException{path=p; if(Files.exists(p)){state=gson.fromJson(Files.readString(p),State.class);if(state==null||state.listings==null||state.claims==null)throw new IOException("Invalid auction ledger");}else state=new State();normalizeState();}
 private void normalizeState(){if(state.processed==null)state.processed=new HashSet<>();if(state.bankMilliBalances==null)state.bankMilliBalances=new LinkedHashMap<>();if(state.bankFeeRemainders==null)state.bankFeeRemainders=new LinkedHashMap<>();}
 private void save()throws IOException{
  Files.createDirectories(path.getParent());Path tmp=path.resolveSibling(path.getFileName()+".tmp");byte[] bytes=gson.toJson(state).getBytes(StandardCharsets.UTF_8);
  try(FileChannel f=FileChannel.open(tmp,StandardOpenOption.CREATE,StandardOpenOption.TRUNCATE_EXISTING,StandardOpenOption.WRITE)){ByteBuffer b=ByteBuffer.wrap(bytes);while(b.hasRemaining())f.write(b);f.force(true);}
  Files.move(tmp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
  try(FileChannel dir=FileChannel.open(path.getParent(),StandardOpenOption.READ)){dir.force(true);}
 }
 private interface Op<T>{T run();}
 private <T>T change(Op<T> op)throws IOException{
  String before=gson.toJson(state);
  try{T result=op.run();save();return result;}
  catch(IOException e){
   // A directory sync can fail after rename: reload disk instead of assuming rollback.
   try{state=Files.exists(path)?gson.fromJson(Files.readString(path),State.class):gson.fromJson(before,State.class);normalizeState();}
   catch(Exception readError){e.addSuppressed(readError);state=gson.fromJson(before,State.class);normalizeState();}
   throw e;
  }
  catch(RuntimeException e){state=gson.fromJson(before,State.class);normalizeState();throw e;}
 }
 private static void require(boolean test,String message){if(!test)throw new IllegalArgumentException(message);}
 private static String token(){return UUID.randomUUID().toString();}
 private static String bankOwner(String owner){UUID.fromString(Objects.requireNonNull(owner,"owner"));return owner;}
 private static long bankAmount(long amount){require(amount>0&&amount<=MAX_BANK_MILLIEMERALDS,"Invalid bank amount");return amount;}
 private long balance(String owner){return state.bankMilliBalances.getOrDefault(owner,0L);}
 private void putBalance(String owner,long amount){if(amount<0||amount>MAX_BANK_MILLIEMERALDS)throw new IllegalArgumentException("Bank balance out of range");if(amount==0)state.bankMilliBalances.remove(owner);else state.bankMilliBalances.put(owner,amount);}
 private void markProcessed(String operationId){require(operationId!=null&&!operationId.isBlank(),"Missing operation ID");state.processed.add(operationId);}
 public synchronized long bankBalanceMilli(String owner){return balance(bankOwner(owner));}
 public synchronized long nextBankFeeWorldTime(){return state.nextBankFeeWorldTime;}
 public synchronized void initializeBankFeeSchedule(long worldTime,long periodTicks)throws IOException{
  require(worldTime>=0&&periodTicks>0,"Invalid bank fee schedule");
  if(state.nextBankFeeWorldTime>0)return;
  change(()->{if(state.nextBankFeeWorldTime<=0)state.nextBankFeeWorldTime=Math.addExact(worldTime,periodTicks);return null;});
 }
 public synchronized void bankDeposit(String owner,long amountMilli,String operationId)throws IOException{
  owner=bankOwner(owner);amountMilli=bankAmount(amountMilli);final String id=owner;final long amount=amountMilli;
  change(()->{if(state.processed.contains(operationId))return null;putBalance(id,Math.addExact(balance(id),amount));markProcessed(operationId);return null;});
 }
 public synchronized void bankWithdraw(String owner,long amountMilli,String operationId)throws IOException{
  owner=bankOwner(owner);amountMilli=bankAmount(amountMilli);final String id=owner;final long amount=amountMilli;
  change(()->{if(state.processed.contains(operationId))return null;long current=balance(id);require(current>=amount,"Insufficient bank balance");putBalance(id,current-amount);markProcessed(operationId);return null;});
 }
 public synchronized void bankShopPurchase(String owner,String feeOwner,long priceMilli,long feeMilli,String operationId)throws IOException{
  owner=bankOwner(owner);feeOwner=bankOwner(feeOwner);require(priceMilli>=0&&priceMilli<=MAX_BANK_MILLIEMERALDS,"Invalid shop price");require(feeMilli>=0&&feeMilli<=MAX_BANK_MILLIEMERALDS,"Invalid shop fee");
  final String buyer=owner,recipient=feeOwner;final long price=priceMilli,fee=feeMilli;final long total=Math.addExact(price,fee);
  change(()->{if(state.processed.contains(operationId))return null;long current=balance(buyer);require(current>=total,"Insufficient bank balance");putBalance(buyer,current-total);if(fee>0)putBalance(recipient,Math.addExact(balance(recipient),fee));markProcessed(operationId);return null;});
 }
 /** Charge fees against world-time months; fractional milli-emerald fees carry forward per account. */
 public synchronized BankFeeSettlement settleBankFees(long worldTime,long periodTicks,int percent,String feeOwner)throws IOException{
  require(worldTime>=0&&periodTicks>0&&percent>=1&&percent<=5,"Invalid bank fee policy");feeOwner=bankOwner(feeOwner);final String recipient=feeOwner;
  if(state.nextBankFeeWorldTime>0&&worldTime<state.nextBankFeeWorldTime)return new BankFeeSettlement(false,0,Map.of());
  return change(()->{
   if(state.nextBankFeeWorldTime<=0){state.nextBankFeeWorldTime=Math.addExact(worldTime,periodTicks);return new BankFeeSettlement(true,0,Map.of());}
   Map<String,Long> fees=new LinkedHashMap<>();long periods=0;
   while(worldTime>=state.nextBankFeeWorldTime&&periods<100_000){
    long totalThisPeriod=0;
    for(Map.Entry<String,Long> entry:new ArrayList<>(state.bankMilliBalances.entrySet())){
     String account=entry.getKey();long current=entry.getValue();if(current<=0)continue;
     long previousRemainder=state.bankFeeRemainders.getOrDefault(account,0L);
     long scaled=Math.addExact(Math.multiplyExact(current,(long)percent),previousRemainder);
     long fee=scaled/100L;state.bankFeeRemainders.put(account,scaled%100L);
     if(fee>0){putBalance(account,current-fee);fees.merge(account,fee,Math::addExact);totalThisPeriod=Math.addExact(totalThisPeriod,fee);}
    }
    if(totalThisPeriod>0)putBalance(recipient,Math.addExact(balance(recipient),totalThisPeriod));
    state.nextBankFeeWorldTime=Math.addExact(state.nextBankFeeWorldTime,periodTicks);periods++;
   }
   if(periods==100_000&&worldTime>=state.nextBankFeeWorldTime)state.nextBankFeeWorldTime=Math.addExact(worldTime,periodTicks);
   return new BankFeeSettlement(false,periods,fees);
  });
 }
 public static long fee(long price){require(price>0,"Price must be positive");return price/20+(price%20==0?0:1);}
 public static long payable(long price){return Math.addExact(price,fee(price));}
 public static long payable(Listing listing,long price){
  require(listing.channel!=null,"Listing fee policy missing");
  if("online".equals(listing.channel))return payable(price);
  require("barrel".equals(listing.channel)||"local".equals(listing.channel),"Unknown fee policy");
  require(price>0,"Price must be positive");return price;
 }
 private void proceeds(Listing l,long amount,String reason){
  long fee="local".equals(l.channel)?0:fee(amount);
  long sellerAmount="barrel".equals(l.channel)?amount-fee:amount;
  if(sellerAmount>0)claim(l.seller,null,sellerAmount,reason);
  if(fee>0)claim(l.feeRecipient,null,fee,"market fee");
 }
 private Claim claim(String owner,String item,long money,String reason){Claim c=new Claim();c.id=token();c.owner=owner;c.item=item;c.emeralds=money;c.reason=reason;state.claims.put(c.id,c);return c;}
 private Listing active(String id){Listing l=state.listings.get(id);require(l!=null&&"active".equals(l.status),"Listing not active");return l;}
 public synchronized Listing create(String house,String seller,String item,long price,String mode,long end)throws IOException{
  return create(house,seller,item,price,mode,end,token(),token());
 }
 public synchronized Listing create(String house,String seller,String item,long price,String mode,long end,String listingId,String operationId)throws IOException{
  return create(house,seller,item,price,mode,end,listingId,operationId,System.currentTimeMillis());
 }
 public synchronized Listing create(String house,String seller,String item,long price,String mode,long end,String listingId,String operationId,long createdAt)throws IOException{
  return create(house,seller,item,price,mode,end,listingId,operationId,createdAt,"barrel",house);
 }
 public synchronized Listing create(String house,String seller,String item,long price,String mode,long end,String listingId,String operationId,long createdAt,String channel,String feeRecipient)throws IOException{
  Objects.requireNonNull(operationId,"operationId");Objects.requireNonNull(listingId,"listingId");
  Listing created=change(()->{if(state.processed.contains(operationId)){Listing existing=state.listings.get(listingId);require(existing!=null,"Recovery listing unavailable");return existing;}require(!state.listings.containsKey(listingId),"Listing already exists");require(house!=null&&!house.isBlank()&&seller!=null&&!seller.isBlank()&&item!=null&&!item.isBlank(),"Missing listing details");require("barrel".equals(channel)||"local".equals(channel)||"online".equals(channel),"Invalid market channel");require("local".equals(channel)||(feeRecipient!=null&&!feeRecipient.isBlank()),"Missing fee recipient");require("fixed".equals(mode)||"bid".equals(mode),"Invalid listing type");if("bid".equals(mode))require(end>createdAt,"End time must be after creation");Listing l=new Listing();l.id=listingId;l.house=house;l.seller=seller;l.item=item;l.price=price;l.mode=mode;l.channel=channel;l.feeRecipient=feeRecipient;payable(l,price);l.end=end;l.status="active";state.listings.put(l.id,l);state.processed.add(operationId);return l;});
  return gson.fromJson(gson.toJson(created),Listing.class);
 }
 public synchronized void buy(String id,String buyer)throws IOException{buy(id,buyer,token());}
 public synchronized void buy(String id,String buyer,String operationId)throws IOException{
  Objects.requireNonNull(operationId,"operationId");
  change(()->{if(state.processed.contains(operationId))return null;Listing l=active(id);require("fixed".equals(l.mode),"Not a fixed-price listing");require(buyer!=null&&!buyer.isBlank()&&!buyer.equals(l.seller),"Invalid buyer");payable(l,l.price);l.status="sold";claim(buyer,l.item,0,"purchase");proceeds(l,l.price,"sale proceeds");state.processed.add(operationId);return null;});
 }
 public synchronized void bid(String id,String bidder,long amount,long now)throws IOException{bid(id,bidder,amount,now,token());}
 public synchronized void bid(String id,String bidder,long amount,long now,String operationId)throws IOException{
  Objects.requireNonNull(operationId,"operationId");
  change(()->{if(state.processed.contains(operationId))return null;Listing l=active(id);require("bid".equals(l.mode)&&now<l.end,"Bidding closed");require(bidder!=null&&!bidder.isBlank()&&!bidder.equals(l.seller),"Invalid bidder");require(amount>=l.price&&amount>l.bid,"Bid too low");payable(l,amount);if(l.bidder!=null)claim(l.bidder,null,payable(l,l.bid),"outbid refund");l.bidder=bidder;l.bid=amount;state.processed.add(operationId);return null;});
 }
 public synchronized void settle(String id,long now)throws IOException{
  change(()->{Listing l=active(id);require("bid".equals(l.mode)&&now>=l.end,"Auction has not ended");payable(l,l.price);l.status="ended";if(l.bidder==null)claim(l.seller,l.item,0,"unsold item");else{claim(l.bidder,l.item,0,"winning bid");proceeds(l,l.bid,"auction proceeds");}return null;});
 }
 public synchronized void cancel(String id,String seller)throws IOException{
  change(()->{Listing l=active(id);require(l.seller.equals(seller),"Only seller may cancel");require(l.bidder==null,"Cannot cancel an auction with bids");l.status="cancelled";claim(seller,l.item,0,"cancelled listing");return null;});
 }
 /** Return each active listing and any outstanding bid when its physical house is removed. */
 public synchronized int closeHouse(String house,String channel,String owner)throws IOException{
  return change(()->{require(house!=null&&!house.isBlank()&&owner!=null&&!owner.isBlank()&&("local".equals(channel)||"barrel".equals(channel)),"Invalid physical market");
   int count=0;for(Listing l:state.listings.values())if("active".equals(l.status)&&house.equals(l.house)&&channel.equals(l.channel)){
    require(owner.equals(l.feeRecipient),"Market ownership mismatch");payable(l,l.price);l.status="cancelled";claim(l.seller,l.item,0,"market removed");if(l.bidder!=null)claim(l.bidder,null,payable(l,l.bid),"market removed refund");count++;
   }return count;});
 }
 public synchronized List<Listing> listings(){List<Listing> out=new ArrayList<>();for(Listing l:state.listings.values())out.add(gson.fromJson(gson.toJson(l),Listing.class));return out;}
 public synchronized boolean processed(String operationId){return state.processed.contains(operationId);}
 public synchronized List<Claim> claims(String owner){List<Claim> out=new ArrayList<>();for(Claim c:state.claims.values())if(owner.equals(c.owner))out.add(gson.fromJson(gson.toJson(c),Claim.class));return out;}
 public synchronized void acknowledgeClaim(String id,String owner)throws IOException{acknowledgeClaim(id,owner,token());}
 public synchronized void acknowledgeClaim(String id,String owner,String operationId)throws IOException{Objects.requireNonNull(operationId,"operationId");change(()->{if(state.processed.contains(operationId))return null;Claim c=state.claims.get(id);require(c!=null&&c.owner.equals(owner),"Claim unavailable");state.claims.remove(id);state.processed.add(operationId);return null;});}
 public synchronized void acknowledgeEmeralds(String id,String owner,long amount,String operationId)throws IOException{
  Objects.requireNonNull(operationId,"operationId");change(()->{if(state.processed.contains(operationId))return null;Claim c=state.claims.get(id);require(c!=null&&c.owner.equals(owner)&&c.item==null,"Claim unavailable");require(amount>0&&amount<=c.emeralds,"Invalid claim amount");c.emeralds-=amount;if(c.emeralds==0)state.claims.remove(id);state.processed.add(operationId);return null;});
 }
}
