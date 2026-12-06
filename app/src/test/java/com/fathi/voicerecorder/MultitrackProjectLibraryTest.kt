package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class MultitrackProjectLibraryTest {
 private fun folder()=Files.createTempDirectory("project-library").toFile()
 private fun project()=MultitrackProject("Saved decisions",48000,emptyList(),emptyList())
 private fun rejects(action:()->Unit) {try{action();fail("Expected rejection")}catch(_:IllegalArgumentException){}}
 @Test fun missingDirectoryIsAnEmptyLibraryWithoutCreation(){val f=File(folder(),"absent");assertTrue(MultitrackProjectLibrary.list(f).isEmpty());assertFalse(f.exists())}
 @Test fun listsOnlyRegularProjectsNewestFirst(){val r=folder();File(r,"other.wav").writeText("untouched");File(r,"directory.vrm").mkdir();val a=File(r,"a.vrm").apply{writeText("a");setLastModified(10000)};val b=File(r,"b.vrm").apply{writeText("b");setLastModified(20000)};assertEquals(listOf(b.name,a.name),MultitrackProjectLibrary.list(r).map{it.filename});assertEquals("untouched",File(r,"other.wav").readText())}
 @Test fun loadPreservesAllDecisionsAndDoesNotRewriteFile(){val r=folder();val f=File(r,"saved.vrm");MultitrackProjectFile.saveNew(project(),f);val before=f.readBytes();assertEquals(project(),MultitrackProjectLibrary.load(r,f.name));assertArrayEquals(before,f.readBytes())}
 @Test fun traversalAndWrongExtensionsAreRejected(){val r=folder();for(name in listOf("../outside.vrm","a/b.vrm","a\\b.vrm","saved.wav","\n.vrm"))rejects{MultitrackProjectLibrary.load(r,name)}}
 @Test fun symbolicFilesAndDirectoriesAreRejected(){val r=folder();val target=File(r,"target.vrm");MultitrackProjectFile.saveNew(project(),target);val link=File(r,"link.vrm");Files.createSymbolicLink(link.toPath(),target.toPath());assertEquals(listOf("target.vrm"),MultitrackProjectLibrary.list(r).map{it.filename});rejects{MultitrackProjectLibrary.load(r,link.name)};val parent=folder();val directory=File(parent,"linked");Files.createSymbolicLink(directory.toPath(),r.toPath());rejects{MultitrackProjectLibrary.list(directory)};rejects{MultitrackProjectLibrary.load(directory,target.name)}}
}
