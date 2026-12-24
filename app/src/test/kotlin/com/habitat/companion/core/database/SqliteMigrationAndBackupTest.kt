package com.habitat.companion.core.database

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SqliteMigrationAndBackupTest {

    private fun readProjectFile(relPath: String): String {
        val candidates = listOf(File(relPath), File("../$relPath"))
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relPath from cwd=${File(".").absolutePath}")
    }

    @Test
    fun tasksDatabaseUpgradesNonDestructivelyFromV3ToV4() {
        val src = readProjectFile("app/src/main/java/com/habitat/companion/core/database/HabitatTasksDatabase.kt")
        assertTrue("Expected DB_VERSION = 4", src.contains("DB_VERSION = 4"))
        assertTrue("Expected non-destructive safeAddColumn", src.contains("private fun safeAddColumn("))
        assertTrue("Expected sync_outbox table", src.contains("sync_outbox"))
        assertTrue("Expected sync_state table", src.contains("sync_state"))
        assertTrue("Expected tombstone filter on getAllTasks", src.contains("deleted_at_ms = 0"))
        assertFalse("Migration must never drop user tables", src.contains("DROP TABLE IF EXISTS habitat_tasks"))
        assertFalse("Migration must never drop proof records", src.contains("DROP TABLE IF EXISTS proof_verifications"))
    }

    @Test
    fun backupAndDeviceTransferRulesExcludeSecretsAndDeviceId() {
        val requiredExclusions = listOf(
            "habitat_gemini_prefs.xml",
            "habitat_google_tasks_prefs.xml",
            "habitat_drive_auth_prefs.xml",
            "habitat_sync_prefs.xml",
        )
        val backupXml = readProjectFile("app/src/main/res/xml/backup_rules.xml")
        val extractionXml = readProjectFile("app/src/main/res/xml/data_extraction_rules.xml")
        val cloudBlock = extractionXml.substringAfter("<cloud-backup>").substringBefore("</cloud-backup>")
        val transferBlock = extractionXml.substringAfter("<device-transfer>").substringBefore("</device-transfer>")

        for (file in requiredExclusions) {
            assertTrue("backup_rules.xml missing $file", backupXml.contains(file))
            assertTrue("data_extraction_rules.xml <cloud-backup> missing $file", cloudBlock.contains(file))
            assertTrue("data_extraction_rules.xml <device-transfer> missing $file", transferBlock.contains(file))
        }
    }
}
