package com.fiesta.auction;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.LinkedHashMap;
import java.util.Map;

/** Marker and server-side action map for Fiesta's bank and shop inventories. */
final class MarketUiHolder implements InventoryHolder {
 final String kind;
 final int page;
 final String itemId;
 final Map<Integer,String> entries=new LinkedHashMap<>();
 private Inventory inventory;
 MarketUiHolder(String kind,int page,String itemId){this.kind=kind;this.page=page;this.itemId=itemId;}
 void inventory(Inventory value){inventory=value;}
 @Override public Inventory getInventory(){return inventory;}
}
