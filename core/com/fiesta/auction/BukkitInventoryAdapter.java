package com.fiesta.auction;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import java.io.*;
import java.util.*;

/** Player storage adapter; all calls must occur on the primary server thread. */
public final class BukkitInventoryAdapter implements TransactionCoordinator.Inventory {
 private final Player player;
 public BukkitInventoryAdapter(Player player){this.player=Objects.requireNonNull(player);}
 public static byte[] encode(ItemStack[] items)throws IOException{
  ByteArrayOutputStream bytes=new ByteArrayOutputStream();
  try(DataOutputStream out=new DataOutputStream(bytes)){
   out.writeInt(items.length);
   for(ItemStack item:items){
    if(item==null||item.getType().isAir()){out.writeInt(-1);continue;}
    byte[] blob=item.serializeAsBytes();out.writeInt(blob.length);out.write(blob);
   }
  }
  return bytes.toByteArray();
 }
 public static ItemStack[] decode(byte[] bytes)throws IOException{
  try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(bytes))){
   int n=in.readInt();if(n!=36)throw new IOException("Invalid inventory length");ItemStack[] items=new ItemStack[n];
   for(int i=0;i<n;i++){int size=in.readInt();if(size == -1)continue;if(size<0||size>4*1024*1024)throw new IOException("Invalid item data size");byte[] blob=in.readNBytes(size);if(blob.length!=size)throw new EOFException("Incomplete item data");items[i]=ItemStack.deserializeBytes(blob);}
   if(in.available()!=0)throw new IOException("Unexpected trailing inventory data");return items;
  }catch(IllegalArgumentException ex){throw new IOException("Invalid serialized item",ex);}
 }
 public byte[] snapshot()throws IOException{return encode(player.getInventory().getStorageContents());}
 public void applyAndSave(byte[] data)throws IOException{
  ItemStack[] contents=decode(data);player.getInventory().setStorageContents(contents);player.saveData();PlayerSaveVerifier.verifyAndSync(player,contents);
 }
 public static Optional<ItemStack[]> payPlan(ItemStack[] original,long cost){
  List<EmeraldPlanner.Slot> slots=new ArrayList<>();
  for(ItemStack item:original){
   if(item==null||item.getType().isAir())slots.add(null);
   else slots.add(new EmeraldPlanner.Slot(item.getType().name().toLowerCase(Locale.ROOT),item.getAmount(),!item.hasItemMeta()));
  }
  EmeraldPlanner.Result result=EmeraldPlanner.take(slots,cost);if(!result.success)return Optional.empty();
  ItemStack[] after=new ItemStack[original.length];
  for(int i=0;i<after.length;i++){
   EmeraldPlanner.Slot s=result.slots.get(i);if(s==null)continue;
   ItemStack old=original[i];
   if(old!=null&&old.getType().name().equalsIgnoreCase(s.kind)){after[i]=old.clone();after[i].setAmount(s.amount);}
   else if(s.kind.equals("emerald"))after[i]=new ItemStack(Material.EMERALD,s.amount);
   else throw new IllegalStateException("Planner unexpectedly changed non-currency item");
  }
  return Optional.of(after);
 }
 public static Optional<ItemStack[]> giveEmeraldPlan(ItemStack[] original,long amount){
  List<EmeraldPlanner.Slot> slots=new ArrayList<>();
  for(ItemStack item:original){
   if(item==null||item.getType().isAir())slots.add(null);
   else slots.add(new EmeraldPlanner.Slot(item.getType().name().toLowerCase(Locale.ROOT),item.getAmount(),!item.hasItemMeta()));
  }
  EmeraldPlanner.Result result=EmeraldPlanner.give(slots,amount);if(!result.success)return Optional.empty();
  return Optional.of(materialize(original,result));
 }
 private static ItemStack[] materialize(ItemStack[] original,EmeraldPlanner.Result result){
  ItemStack[] after=new ItemStack[original.length];
  for(int i=0;i<after.length;i++){
   EmeraldPlanner.Slot s=result.slots.get(i);if(s==null)continue;ItemStack old=original[i];
   if(old!=null&&old.getType().name().equalsIgnoreCase(s.kind)){after[i]=old.clone();after[i].setAmount(s.amount);}
   else if(s.kind.equals("emerald"))after[i]=new ItemStack(Material.EMERALD,s.amount);
   else throw new IllegalStateException("Planner unexpectedly changed non-currency item");
  }
  return after;
 }
 public static Optional<ItemStack[]> giveItemPlan(ItemStack[] original,ItemStack item){
  if(item==null||item.getType().isAir()||item.getAmount()<=0)return Optional.empty();
  ItemStack[] out=new ItemStack[original.length];for(int i=0;i<out.length;i++)out[i]=original[i]==null?null:original[i].clone();
  int left=item.getAmount();
  for(ItemStack current:out){
   if(current==null||!current.isSimilar(item))continue;
   int room=Math.max(0,Math.min(current.getMaxStackSize(),item.getMaxStackSize())-current.getAmount());
   int n=Math.min(room,left);current.setAmount(current.getAmount()+n);left-=n;if(left==0)return Optional.of(out);
  }
  for(int i=0;i<out.length&&left>0;i++)if(out[i]==null||out[i].getType().isAir()){
   int n=Math.min(item.getMaxStackSize(),left);if(n<=0)return Optional.empty();out[i]=item.clone();out[i].setAmount(n);left-=n;
  }
  return left==0?Optional.of(out):Optional.empty();
 }

}
