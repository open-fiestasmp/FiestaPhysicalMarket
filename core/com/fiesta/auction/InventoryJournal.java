package com.fiesta.auction;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/** Write-ahead journal for physical-inventory operations. Inventory adapter must enforce recovery before play. */
public final class InventoryJournal {
 public enum Recovery { BEFORE, AFTER, CONFLICT }
 public static final class Intent {
  public String id,player,operation,payload,before,after;
 }
 private final Path directory;
 private final Gson gson=new Gson();
 public InventoryJournal(Path directory)throws IOException{this.directory=directory;Files.createDirectories(directory);}
 public static String fingerprint(byte[] inventory){
  try {byte[] hash=MessageDigest.getInstance("SHA-256").digest(inventory);return HexFormat.of().formatHex(hash);}
  catch(NoSuchAlgorithmException ex){throw new IllegalStateException(ex);}
 }
 private void syncDirectory() throws IOException{try(FileChannel d=FileChannel.open(directory,StandardOpenOption.READ)){d.force(true);}}
 private Path path(String player){UUID.fromString(player);return directory.resolve(player+".json");}
 public synchronized Intent prepare(String player,String operation,String payload,byte[] before,byte[] after)throws IOException{
  if(Arrays.equals(before,after))throw new IllegalArgumentException("Inventory state must change");
  Path target=path(player);if(Files.exists(target))throw new IllegalStateException("Pending transaction requires recovery");
  Intent i=new Intent();i.id=UUID.randomUUID().toString();i.player=player;i.operation=Objects.requireNonNull(operation);i.payload=Objects.requireNonNull(payload);i.before=fingerprint(before);i.after=fingerprint(after);
  Path temp=directory.resolve(i.id+".tmp");byte[] data=gson.toJson(i).getBytes(StandardCharsets.UTF_8);
  try(FileChannel c=FileChannel.open(temp,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE)){ByteBuffer b=ByteBuffer.wrap(data);while(b.hasRemaining())c.write(b);c.force(true);}
  try{Files.move(temp,target,StandardCopyOption.ATOMIC_MOVE);syncDirectory();}catch(IOException e){Files.deleteIfExists(temp);throw e;}
  return i;
 }
 public synchronized Intent pending(String player)throws IOException{
  Path p=path(player);if(!Files.exists(p))return null;
  try{Intent i=gson.fromJson(Files.readString(p),Intent.class);if(i==null||!player.equals(i.player)||i.id==null||i.before==null||i.after==null||i.operation==null)throw new IOException("Invalid journal entry");return i;}
  catch(com.google.gson.JsonParseException e){throw new IOException("Invalid journal entry",e);}
 }
 /** Freeze new operations and auction settlement until all interrupted trades are recovered. */
 public synchronized boolean hasPending()throws IOException{
  try(DirectoryStream<Path> files=Files.newDirectoryStream(directory,"*.json")){
   for(Path file:files){
    String name=file.getFileName().toString();String player=name.substring(0,name.length()-5);
    try{UUID.fromString(player);}catch(IllegalArgumentException e){throw new IOException("Invalid journal filename",e);}
    if(pending(player)==null)throw new IOException("Journal entry disappeared");
    return true;
   }
  }
  return false;
 }
 public synchronized List<Intent> pendingEntries()throws IOException{
  List<Intent> entries=new ArrayList<>();
  try(DirectoryStream<Path> files=Files.newDirectoryStream(directory,"*.json")){
   for(Path file:files){String name=file.getFileName().toString(),player=name.substring(0,name.length()-5);try{UUID.fromString(player);}catch(IllegalArgumentException e){throw new IOException("Invalid journal filename",e);}Intent intent=pending(player);if(intent==null)throw new IOException("Journal entry disappeared");entries.add(intent);}
  }
  entries.sort(Comparator.comparing(i->i.player));return entries;
 }
 public Recovery classify(Intent intent,byte[] current){String hash=fingerprint(current);if(hash.equals(intent.before))return Recovery.BEFORE;if(hash.equals(intent.after))return Recovery.AFTER;return Recovery.CONFLICT;}
 public synchronized void clear(String player,String expectedId)throws IOException{
  Intent i=pending(player);if(i==null||!i.id.equals(expectedId))throw new IllegalStateException("Journal entry changed");Files.delete(path(player));syncDirectory();
 }
}
