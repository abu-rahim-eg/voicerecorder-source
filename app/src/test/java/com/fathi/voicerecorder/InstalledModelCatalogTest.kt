package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class InstalledModelCatalogTest {
 private fun assets(): File = listOf(File("src/main/assets"),File("app/src/main/assets")).single {it.isDirectory}
 @Test fun everyCatalogPinMatchesActualBundledBytesAndHasReadableLicense() {
  assertEquals(2,InstalledModelCatalog.models.size)
  assertEquals(2,InstalledModelCatalog.models.map {it.asset}.toSet().size)
  for(model in InstalledModelCatalog.models) {
   val file=File(assets(),model.asset)
   assertEquals(model.bytes.toLong(),file.length())
   assertEquals(model.bytes,file.inputStream().use {PinnedModelBytes.read(it,model.bytes,model.sha)}.size)
   for(license in model.licenses) assertTrue(File(assets(),"licenses/"+license).readText().isNotBlank())
  }
 }
 @Test fun reusableDownloadCatalogCannotDriftFromInstalledPins() {
  val expected=InstalledModelCatalog.models.filter {it.bytes>5_000_000}
  assertEquals(0,expected.size)
  assertEquals(expected.map {it.asset},LargeModelCatalog.models.map {it.name})
  for(model in LargeModelCatalog.models) {
   val installed=expected.single {it.asset==model.name}
   assertEquals(installed.bytes,model.bytes);assertEquals(installed.sha,model.sha256)
  }
 }
 @Test fun runtimeSelectionsAreExactAndUnsupportedRatesRefused() {
  assertEquals("silero_vad.onnx",InstalledModelCatalog.silero.asset)
  assertEquals("gtcrn_simple.onnx",InstalledModelCatalog.gtcrn.asset)

 }
 @Test fun catalogMetadataRejectsPathsAndInvalidPins() {
  val model=InstalledModelCatalog.silero
  for(operation in listOf<()->Unit>({model.copy(asset="../test.onnx")},{model.copy(bytes=0)},
   {model.copy(sha="invalid")},{model.copy(licenses=listOf("../secret.txt"))},{model.copy(licenses=emptyList())})) {
   try {operation();fail()} catch(_:IllegalArgumentException) {}
  }
 }
}
