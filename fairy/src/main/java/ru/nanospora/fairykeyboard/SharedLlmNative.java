// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;

/** Native lifecycle is owned by a serial worker; only cancellation may overlap answer(). */
final class SharedLlmNative {
 private SharedLlmNative() {}
 static boolean load(){
  try{System.loadLibrary("lapki_llm");return nativeApi()==1;}
  catch(LinkageError|SecurityException e){return false;}
 }
 private static native int nativeApi();
 static native long nativeCreate() throws java.io.IOException;
 static native byte[] nativeAnswer(long handle,long ticket,int fd,long bytes,byte[] prompt,int threads)
     throws java.io.IOException;
 static native void nativeCancel(long handle,long ticket);
 static native void nativeClose(long handle);
}
