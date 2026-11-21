import com.fiesta.auction.InventoryJournal;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
public class JournalTest {
 static byte[] b(String s){return s.getBytes(StandardCharsets.UTF_8);}
 public static void main(String[] a)throws Exception{
  Path path=Files.createTempDirectory("fiesta-journal-test");String player="954b157e-fc43-4d8d-9096-bb6bb96680fa";
  InventoryJournal j=new InventoryJournal(path);InventoryJournal.Intent i=j.prepare(player,"buy","payload",b("before"),b("after"));
  InventoryJournal restarted=new InventoryJournal(path);InventoryJournal.Intent p=restarted.pending(player);
  if(!restarted.hasPending())throw new AssertionError("pending journal must freeze market");
  if(restarted.pendingEntries().size()!=1||!restarted.pendingEntries().get(0).id.equals(i.id))throw new AssertionError("pending status report");
  if(!p.id.equals(i.id))throw new AssertionError("persistence");
  if(restarted.classify(p,b("before"))!=InventoryJournal.Recovery.BEFORE)throw new AssertionError("before");
  if(restarted.classify(p,b("after"))!=InventoryJournal.Recovery.AFTER)throw new AssertionError("after");
  if(restarted.classify(p,b("different"))!=InventoryJournal.Recovery.CONFLICT)throw new AssertionError("conflict");
  try{restarted.prepare(player,"buy","payload",b("1"),b("2"));throw new AssertionError("duplicate");}catch(IllegalStateException expected){}
  restarted.clear(player,p.id);if(restarted.pending(player)!=null)throw new AssertionError("clear");
  if(restarted.hasPending())throw new AssertionError("market should resume after recovery");
  System.out.println("Journal tests passed: restart, before/after/conflict detection, and pending transaction protection.");
 }
}
