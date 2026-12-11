package com.fiesta.auction;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;

/** Validated, buy-only static catalog paid from the digital emerald bank. */
public final class ShopCatalog {
 public static final class Entry {
  public final String id;
  public final Material material;
  public final int amount;
  public final long priceEmeralds;
  public final String category;
  private Entry(String id,Material material,int amount,long priceEmeralds,String category){this.id=id;this.material=material;this.amount=amount;this.priceEmeralds=priceEmeralds;this.category=category;}
  public ItemStack createItem(){return new ItemStack(material,amount);}
  public long priceMilli(){return EmeraldAmount.toMilli(priceEmeralds);}
  public long feeMilli(int percent){return Math.multiplyExact(priceMilli(),percent)/100L;}
 }
 private final List<Entry> entries;
 private final Map<String,Entry> byId;
 private ShopCatalog(List<Entry> entries){this.entries=List.copyOf(entries);Map<String,Entry> map=new LinkedHashMap<>();for(Entry e:entries)map.put(e.id,e);byId=Map.copyOf(map);}
 public static ShopCatalog load(Path path)throws IOException{
  YamlConfiguration yaml=YamlConfiguration.loadConfiguration(path.toFile());ConfigurationSection section=yaml.getConfigurationSection("items");
  if(section==null)throw new IOException("shop.yml needs an items section");
  List<Entry> entries=new ArrayList<>();Set<String> ids=new HashSet<>();
  for(String id:section.getKeys(false)){
   ConfigurationSection item=section.getConfigurationSection(id);if(item==null)throw new IOException("Invalid shop entry: "+id);
   Material material=Material.matchMaterial(item.getString("material",""));int amount=item.getInt("amount",0);int price=item.getInt("price-emeralds",0);String category=item.getString("category","General");
   if(!id.matches("[a-z0-9_-]{1,32}")||!ids.add(id)||material==null||!material.isItem()||material.isAir()||amount<1||amount>material.getMaxStackSize()||price<0||price>1_000_000||category==null||category.isBlank())throw new IOException("Invalid shop entry: "+id);
   entries.add(new Entry(id,material,amount,price,category));
  }
  if(entries.isEmpty())throw new IOException("Shop catalog is empty");
  entries.sort(Comparator.comparing((Entry e)->e.category.toLowerCase(Locale.ROOT)).thenComparing(e->e.id));
  return new ShopCatalog(entries);
 }
 public List<Entry> entries(){return entries;}
 public Entry get(String id){return byId.get(id);}
}
