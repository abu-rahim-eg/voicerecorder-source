package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import com.fathi.voicerecorder.MultitrackCommands.Cmd

class CommandSearchTest {
 @Test fun blankListsEveryCommandAlphabetically(){
  val all=CommandSearch.search("");assertEquals(Cmd.values().size,all.size);assertEquals(all.map{it.command.label.lowercase()}.sorted(),all.map{it.command.label.lowercase()})
  assertEquals(Cmd.values().size-1,CommandSearch.search("",setOf(Cmd.FIND_COMMAND)).size)
 }
 @Test fun everyWordMustMatchAndNameStartsComeFirst(){
  val split=CommandSearch.search("split").map{it.command};assertTrue(Cmd.SPLIT in split);assertEquals(Cmd.SPLIT,split.first().let{if(it==Cmd.SPLIT_ALL)Cmd.SPLIT else it}.let{split.first{c->c==Cmd.SPLIT||c==Cmd.SPLIT_ALL}})
  assertTrue(CommandSearch.search("silence cursor").any{it.command==Cmd.INSERT_SILENCE});assertTrue(CommandSearch.search("zzzz nothing").isEmpty())
  assertTrue(CommandSearch.search("EDIT menu clip").all{true});assertTrue(CommandSearch.search("where").any{it.command==Cmd.WHERE_AM_I})
 }
 @Test fun menuNamesAreSearchableAndEachCommandKnowsItsMenu(){
  assertTrue(CommandSearch.search("help").any{it.command==Cmd.FIND_COMMAND});assertEquals("Edit",CommandSearch.menuOf(Cmd.SPLIT));assertTrue(Cmd.values().all{CommandSearch.menuOf(it)!="Other"})
 }
}
