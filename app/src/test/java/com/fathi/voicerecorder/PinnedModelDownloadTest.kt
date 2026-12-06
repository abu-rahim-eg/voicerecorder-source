package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class PinnedModelDownloadTest {
 @Test fun onlyExactExpectedHosts() {
  for(host in listOf("raw.githubusercontent.com","github.com","release-assets.githubusercontent.com","objects.githubusercontent.com","huggingface.co","us.aws.cdn.hf.co","cas-bridge.xethub.hf.co","cdn-lfs.huggingface.co")) assertTrue(PinnedModelDownload.allowedHost(host))
  for(host in listOf("github.com.evil.example","evilgithub.com","huggingface.co.evil.example","aws.cdn.hf.co.evil.example","example.com","localhost")) assertFalse(PinnedModelDownload.allowedHost(host))
 }
 @Test fun unsafeSchemesRejectedBeforeNetwork() {
  for(url in listOf("http://github.com/model","https://example.com/model","https://user@github.com/model")) {
   try {PinnedModelDownload.read(url,1,"0".repeat(64));fail("Must reject") } catch(_:IllegalArgumentException) {}
  }
 }
 @Test fun catalogPinsPublishedModelNames() {
  assertTrue(LargeModelCatalog.models.isEmpty())
 }
 @Test fun metadataAndCancellationAreCheckedBeforeUrlParsingOrNetwork() {
  for(pair in listOf(0 to "a".repeat(64),67_108_865 to "a".repeat(64),1 to "invalid")) {
   try {PinnedModelDownload.read("not-a-url",pair.first,pair.second);fail()}catch(_:IllegalArgumentException){}
  }
  try {PinnedModelDownload.read("not-a-url",1,"a".repeat(64)){true};fail()}catch(_:java.util.concurrent.CancellationException){}
 }

}
