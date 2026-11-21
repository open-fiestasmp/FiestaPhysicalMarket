package com.fiesta.auction;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Purpur 1.21.11-specific verification, staged until crash and compatibility tests pass. */
final class PlayerSaveVerifier {
 private PlayerSaveVerifier(){}
 static void verifyAndSync(Player player,ItemStack[] expected)throws IOException{
  if(!Bukkit.isPrimaryThread())throw new IOException("Player saves must be verified on the main thread");
  Path dir=Bukkit.getWorlds().get(0).getWorldFolder().toPath().resolve("playerdata");
  Path file=dir.resolve(player.getUniqueId()+".dat");
  if(!Files.isRegularFile(file))throw new IOException("Saved player data is missing");
  try(FileChannel data=FileChannel.open(file,StandardOpenOption.READ)){data.force(true);}
  try(FileChannel directory=FileChannel.open(dir,StandardOpenOption.READ)){directory.force(true);}
  CompoundTag data=NbtIo.readCompressed(file,NbtAccounter.create(64L*1024*1024));
  ListTag inventory=data.getList("Inventory").orElseThrow(()->new IOException("Saved inventory is missing"));
  ItemStack[] actual=new ItemStack[36];boolean[] seen=new boolean[36];
  var ops=RegistryOps.create(NbtOps.INSTANCE,((CraftServer)Bukkit.getServer()).getServer().registryAccess());
  try{
   for(int i=0;i<inventory.size();i++){
    CompoundTag entry=inventory.getCompound(i).orElseThrow(()->new IOException("Invalid saved inventory entry"));
    int slot=entry.getByte("Slot").orElseThrow(()->new IOException("Missing saved inventory slot"))&255;
    if(slot>=36)continue;
    if(seen[slot])throw new IOException("Duplicate saved inventory slot");seen[slot]=true;
    net.minecraft.world.item.ItemStack item=net.minecraft.world.item.ItemStack.CODEC.parse(ops,entry).getOrThrow();
    actual[slot]=CraftItemStack.asBukkitCopy(item);
   }
  }catch(RuntimeException ex){throw new IOException("Could not read saved inventory",ex);}
  if(expected.length!=36)throw new IOException("Unexpected inventory length");
  for(int i=0;i<36;i++){
   ItemStack a=expected[i],b=actual[i];boolean emptyA=a==null||a.getType().isAir(),emptyB=b==null||b.getType().isAir();
   if(emptyA!=emptyB||(!emptyA&&(a.getAmount()!=b.getAmount()||!a.isSimilar(b))))throw new IOException("Saved inventory does not match transaction at slot "+i);
  }
 }
}
