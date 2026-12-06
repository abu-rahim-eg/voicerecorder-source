package com.fathi.voicerecorder

/** Capability policy only. Provider write flags do not prove safe transactional editing.
 * No URI path fabrication, implicit staging copy, or mutation of existing recordings. */
internal object RecordingCapabilities {
 enum class Location{LOCAL_FILE,PRIMARY_URI,LINKED_URI}
 enum class Operation{OPEN,SHARE,VERIFY,EDIT_IN_PLACE,CONTINUE,RENAME,DELETE,EXPLICIT_EDIT_COPY}
 data class Decision(val allowed:Boolean,val reason:String)
 fun decide(location:Location,operation:Operation):Decision=when(location){
  Location.LOCAL_FILE->Decision(true,"Use existing local validation and explicit operation confirmation.")
  Location.PRIMARY_URI->when(operation){
   Operation.OPEN,Operation.SHARE->Decision(true,"Requires current provider metadata check and explicit user action.")
   Operation.VERIFY->Decision(true,"Read-only full-content check, not permanent availability proof.")
   Operation.EXPLICIT_EDIT_COPY->Decision(false,"Primary editing-copy workflow is not implemented. Do not stage implicitly.")
   else->Decision(false,"Primary URI mutation is not implemented transactionally. Local recovery edits do not update the primary. No implicit provider or local copy.")
  }
  Location.LINKED_URI->when(operation){
   Operation.OPEN,Operation.SHARE,Operation.VERIFY->Decision(true,"Read-only access, current grant and provider validation required.")
   Operation.EXPLICIT_EDIT_COPY->Decision(false,"Use the existing explicit import workflow with collision review, never implicit staging.")
   else->Decision(false,"Linked documents are read-only. Never infer mutation authority from provider flags.")
  }
 }
}
