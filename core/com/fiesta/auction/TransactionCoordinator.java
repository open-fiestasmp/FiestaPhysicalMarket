package com.fiesta.auction;
import java.io.IOException;
import java.util.Objects;
/** Coordinates an inventory operation and an idempotent ledger action via a persistent intent. */
public final class TransactionCoordinator {
 public interface Inventory {
  byte[] snapshot() throws IOException;
  void applyAndSave(byte[] data) throws IOException;
 }
 public interface Ledger {
  /** Apply exactly once using intent.id; repeated invocations must be harmless. */
  void apply(InventoryJournal.Intent intent) throws IOException;
  boolean applied(InventoryJournal.Intent intent) throws IOException;
 }
 private final InventoryJournal journal;private final Ledger ledger;
 public TransactionCoordinator(InventoryJournal journal,Ledger ledger){this.journal=Objects.requireNonNull(journal);this.ledger=Objects.requireNonNull(ledger);}
 public synchronized void execute(String player,String action,String payload,byte[] after,Inventory inventory)throws IOException{
  if(journal.hasPending())throw new IOException("Trading is paused while an interrupted transaction is recovered.");
  byte[] before=inventory.snapshot();
  InventoryJournal.Intent intent=journal.prepare(player,action,payload,before,after);
  inventory.applyAndSave(after);
  ledger.apply(intent);
  journal.clear(player,intent.id);
 }
 public synchronized InventoryJournal.Recovery recover(String player,Inventory inventory)throws IOException{
  InventoryJournal.Intent intent=journal.pending(player);
  if(intent==null)return null;
  byte[] current=inventory.snapshot();InventoryJournal.Recovery status=journal.classify(intent,current);
  // Re-save and verify AFTER before committing: a previous save could have failed silently.
  if(status==InventoryJournal.Recovery.AFTER){inventory.applyAndSave(current);ledger.apply(intent);journal.clear(player,intent.id);}
  else if(status==InventoryJournal.Recovery.BEFORE){
   if(ledger.applied(intent))return InventoryJournal.Recovery.CONFLICT;
   journal.clear(player,intent.id);
  }
  return status; // CONFLICT is deliberately retained for staff review.
 }
}
