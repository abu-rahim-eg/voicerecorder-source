package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CancellationException

class ModelFolderScanTest {
 private fun scan(entries:List<ModelFolderScan.Entry>,limit:Int=4096):ModelFolderScan.Result{val items=entries.iterator();return ModelFolderScan.scan("model.onnx",{if(items.hasNext())items.next()else null},limit=limit)}
 @Test fun exactNameFoundWhileEveryIdentityIsInventoried(){val r=scan(listOf(ModelFolderScan.Entry("1","model.onnx"),ModelFolderScan.Entry("2","other")));assertEquals("1",r.match);assertEquals(setOf("1","2"),r.ids)}
 @Test fun missingIsEstablishedOnlyAfterEnd(){val r=scan(listOf(ModelFolderScan.Entry("1","other")));assertNull(r.match);assertEquals(setOf("1"),r.ids)}
 @Test fun duplicateNameAfterFirstMatchIsRefused(){try{scan(listOf(ModelFolderScan.Entry("1","model.onnx"),ModelFolderScan.Entry("2","model.onnx")));fail()}catch(_:IOException){}}
 @Test fun scanLimitBoundsRepeatedProviderRows(){var calls=0;try{ModelFolderScan.scan("model.onnx",{calls++;ModelFolderScan.Entry(calls.toString(),"other")},limit=3);fail()}catch(_:IOException){};assertEquals(4,calls)}
 @Test fun repeatedOrBlankIdentityIsRefused(){for(ids in listOf(listOf("1","1"),listOf(""))){try{scan(ids.map{ModelFolderScan.Entry(it,"other")});fail()}catch(_:IOException){}}}
 @Test fun cancellationDuringProviderNextDiscardsPartialScan(){var stop=false;try{ModelFolderScan.scan("model.onnx",{stop=true;ModelFolderScan.Entry("1","model.onnx")},{stop});fail()}catch(_:CancellationException){}}
 @Test fun initiallyCancelledNeverCallsProvider(){var called=false;try{ModelFolderScan.scan("model.onnx",{called=true;null},{true});fail()}catch(_:CancellationException){};assertFalse(called)}
}
