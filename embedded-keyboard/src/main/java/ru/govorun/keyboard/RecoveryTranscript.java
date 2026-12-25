// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard;
/** Recovery is cleared at the next fresh dictation or edit. Never silently drop its tail. */
public final class RecoveryTranscript {
 private RecoveryTranscript(){}
 public static String append(String retained,String fresh){
  return retained.isEmpty()?fresh:retained+" "+fresh;
 }
}
