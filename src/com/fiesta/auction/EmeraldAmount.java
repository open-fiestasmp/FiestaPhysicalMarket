package com.fiesta.auction;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Formatting helpers for the bank's thousandth-emerald accounting unit. */
final class EmeraldAmount {
 private EmeraldAmount(){}
 static long toMilli(long emeralds){return Math.multiplyExact(emeralds,AuctionLedger.MILLIEMERALDS_PER_EMERALD);}
 static String format(long milli){
  return BigDecimal.valueOf(milli,3).setScale(3,RoundingMode.DOWN).stripTrailingZeros().toPlainString();
 }
}
