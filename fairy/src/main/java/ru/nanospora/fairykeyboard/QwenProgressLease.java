package ru.nanospora.fairykeyboard;
/** Main-thread operation ownership, stale callbacks cannot clear another edit. */
final class QwenProgressLease {
 private long serial;
 long begin(){return ++serial;}
 boolean owns(long token){return token==serial;}
 boolean end(long token){if(!owns(token))return false;serial++;return true;}
}
