// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;

/** One explicit operation; stale notification actions cannot cancel a newer operation. */
final class SpeechDownloadLease {
 private long generation, active;
 private boolean cancelled;
 synchronized long claim(){if(active!=0)return 0;active=++generation;cancelled=false;return active;}
 synchronized boolean owns(long token){return token!=0&&token==active;}
 synchronized boolean cancel(long token){if(!owns(token))return false;cancelled=true;return true;}
 synchronized boolean stopped(long token){return !owns(token)||cancelled;}
 synchronized boolean finish(long token){if(!owns(token))return false;active=0;cancelled=false;return true;}
}
