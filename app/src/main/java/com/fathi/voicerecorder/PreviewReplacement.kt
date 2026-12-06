package com.fathi.voicerecorder

/** Last-wins boundary handoff, shared lock makes invalidation atomic with adoption. */
internal class PreviewReplacement<T> {
 private var pending: T?=null
 private var closed=false
 @Synchronized fun offer(value: T): T? {check(!closed) {"Preview handoff closed"};val old=pending;pending=value;return old}
 /** Atomically reject future offers and return the last pending resource to its owner. */
 @Synchronized fun close():T? {closed=true;val old=pending;pending=null;return old}
 @Synchronized fun invalidate(action: ()->Unit={}): T? {val old=pending;pending=null;action();return old}
 @Synchronized fun adopt(action: (T)->Unit) {val value=pending ?: return;pending=null;action(value)}
}
