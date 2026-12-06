package com.fathi.voicerecorder

/** Binds source-only document operations to the durable local phase journal.
 * No provider implementation is supplied and no production call site invokes execution. */
internal class JournaledUriDocuments(private val delegate:UriSaveAsNewExecutor.Documents,private val phases:UriTransactionJournal):UriSaveAsNewExecutor.Documents{
 override fun openSource(uri:String)=delegate.openSource(uri)
 override fun inventory(tree:String)=delegate.inventory(tree)
 override fun createOwnedNew(tree:String,name:String)=delegate.createOwnedNew(tree,name)
 override fun openNewOutput(uri:String)=delegate.openNewOutput(uri)
 override fun openNewInput(uri:String)=delegate.openNewInput(uri)
 override fun journal(phase:UriSaveAsNewExecutor.Phase,uri:String?){phases.append(phase,uri)}
}
