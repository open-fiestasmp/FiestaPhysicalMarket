import com.fiesta.auction.*;
import java.nio.file.*;
import java.io.IOException;
import java.util.*;
public class CoordinatorTest {
 static final String P="954b157e-fc43-4d8d-9096-bb6bb96680fa";
 static class Inv implements TransactionCoordinator.Inventory {
  byte[] data="before".getBytes();boolean failAfter;
  public byte[] snapshot(){return data.clone();}
  public void applyAndSave(byte[] n)throws IOException{data=n.clone();if(failAfter)throw new IOException("simulated crash after inventory save");}
 }
 public static void main(String[] x)throws Exception{
  InventoryJournal j=new InventoryJournal(Files.createTempDirectory("fiesta-coord"));Set<String> ids=new HashSet<>();boolean[] fail={true};
  TransactionCoordinator.Ledger ledger=new TransactionCoordinator.Ledger(){public void apply(InventoryJournal.Intent i)throws IOException{ids.add(i.id);if(fail[0])throw new IOException("crash after ledger commit");}public boolean applied(InventoryJournal.Intent i){return ids.contains(i.id);}};
  TransactionCoordinator c=new TransactionCoordinator(j,ledger);Inv inv=new Inv();
  try{c.execute(P,"buy","payload","after".getBytes(),inv);throw new AssertionError();}catch(IOException expected){}
  fail[0]=false;if(c.recover(P,inv)!=InventoryJournal.Recovery.AFTER)throw new AssertionError("recover after");
  if(ids.size()!=1||j.pending(P)!=null)throw new AssertionError("idempotent commit");
  Inv conflict=new Inv();try{c.execute(P,"buy","payload","after".getBytes(),new TransactionCoordinator.Inventory(){public byte[] snapshot(){return "before".getBytes();}public void applyAndSave(byte[] b)throws IOException{throw new IOException("abort");}});}catch(IOException expected){}
  conflict.data="other".getBytes();if(c.recover(P,conflict)!=InventoryJournal.Recovery.CONFLICT||j.pending(P)==null)throw new AssertionError("conflict retained");
  j.clear(P,j.pending(P).id);
  Inv rolledBack=new Inv();try{fail[0]=true;c.execute(P,"buy","payload","after".getBytes(),rolledBack);}catch(IOException expected){}
  rolledBack.data="before".getBytes();
  if(c.recover(P,rolledBack)!=InventoryJournal.Recovery.CONFLICT||j.pending(P)==null)throw new AssertionError("committed ledger with rolled back inventory must remain frozen");
  System.out.println("Transaction coordinator tests passed: restart recovery, idempotent commit, conflict retention.");
 }
}
