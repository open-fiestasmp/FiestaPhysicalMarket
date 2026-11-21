import com.fiesta.auction.*;
import com.google.gson.Gson;
import java.nio.file.*;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.io.IOException;
import java.util.*;

/** Process-crash simulation for the ledger protocol; not a power-loss or Minecraft-save test. */
public final class CrashRecoveryTest {
 static final String PLAYER="309a060e-a4bc-4eb7-9def-642c1d7832fe";
 static final byte[] BEFORE="before".getBytes(StandardCharsets.UTF_8), AFTER="after".getBytes(StandardCharsets.UTF_8);
 static final class DiskInventory implements TransactionCoordinator.Inventory{
  final Path file;final String point;DiskInventory(Path file,String point){this.file=file;this.point=point;}
  public byte[] snapshot()throws IOException{return Files.readAllBytes(file);}
  public void applyAndSave(byte[] data)throws IOException{
   if("prepared".equals(point))Runtime.getRuntime().halt(77);
   Files.write(file,data);try(FileChannel c=FileChannel.open(file,StandardOpenOption.WRITE)){c.force(true);}
   if("inventory".equals(point))Runtime.getRuntime().halt(77);
  }
 }
 static void child(Path root,String point)throws Exception{
  AuctionLedger ledger=new AuctionLedger(root.resolve("ledger.json"));InventoryJournal journal=new InventoryJournal(root.resolve("journal"));MarketDispatcher dispatcher=new MarketDispatcher(ledger);
  TransactionCoordinator.Ledger wrapped=new TransactionCoordinator.Ledger(){public void apply(InventoryJournal.Intent i)throws IOException{dispatcher.apply(i);if("ledger".equals(point))Runtime.getRuntime().halt(77);}public boolean applied(InventoryJournal.Intent i)throws IOException{return dispatcher.applied(i);}};
  MarketDispatcher.Payload payload=new MarketDispatcher.Payload();payload.listing="test-listing";
  new TransactionCoordinator(journal,wrapped).execute(PLAYER,"buy",new Gson().toJson(payload),AFTER,new DiskInventory(root.resolve("inventory"),point));Runtime.getRuntime().halt(77);
 }
 public static void main(String[] args)throws Exception{
  if(args.length>0){child(Path.of(args[0]),args[1]);return;}
  for(String point:List.of("prepared","inventory","ledger","complete")){
   Path root=Files.createTempDirectory("fiesta-crash-");Files.write(root.resolve("inventory"),BEFORE);
   AuctionLedger db=new AuctionLedger(root.resolve("ledger.json"));db.create("house","seller","item",10,"fixed",0,"test-listing","create-op",System.currentTimeMillis(),"barrel","house");
   Process process=new ProcessBuilder(System.getProperty("java.home")+"/bin/java","-cp",System.getProperty("java.class.path"),"CrashRecoveryTest",root.toString(),point).inheritIO().start();
   if(process.waitFor()!=77)throw new AssertionError("child did not stop at "+point);
   AuctionLedger reopened=new AuctionLedger(root.resolve("ledger.json"));InventoryJournal journal=new InventoryJournal(root.resolve("journal"));
   TransactionCoordinator coordinator=new TransactionCoordinator(journal,new MarketDispatcher(reopened));coordinator.recover(PLAYER,new DiskInventory(root.resolve("inventory"),"none"));
   if(journal.hasPending())throw new AssertionError("journal not cleared at "+point);
   boolean completed=!point.equals("prepared");
   if((reopened.claims(PLAYER).size()==1)!=completed||!Arrays.equals(Files.readAllBytes(root.resolve("inventory")),completed?AFTER:BEFORE))throw new AssertionError("incorrect recovery at "+point);
   if(completed&&reopened.claims("seller").size()!=1)throw new AssertionError("duplicate or missing seller claim");
  }
  System.out.println("Crash recovery tests passed: process termination before save, after save, after ledger, and after journal clear.");
 }
}
