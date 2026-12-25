// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;

final class DirectLlmRoute {
 private DirectLlmRoute(){}
 static boolean safeDescriptor(boolean readOnly,boolean regular,long actualBytes,long pinnedBytes){
  return readOnly&&regular&&pinnedBytes>0&&actualBytes==pinnedBytes;
 }
 static boolean mayUseLegacy(boolean inferenceBegan,boolean engineInstalled,boolean descriptorAvailable){
  return !inferenceBegan&&(!engineInstalled||!descriptorAvailable);
 }
}
