// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui;
/** Explicit badge preference with a contrast guard on the actual review background. */
public final class GoogleBadgePolicy {
 public static final String KEY="lapki_google_attribution_badge";
 public static final String AUTO="auto", GREY="grey", WHITE="white";
 private GoogleBadgePolicy(){}
 public static String normalize(String value){return GREY.equals(value)?GREY:WHITE.equals(value)?WHITE:AUTO;}
 public static boolean useWhite(String value,double white,double grey){
  String mode=normalize(value);
  if(WHITE.equals(mode)&&white>=4.5)return true;
  if(GREY.equals(mode)&&grey>=4.5)return false;
  return white>=grey;
 }
}
