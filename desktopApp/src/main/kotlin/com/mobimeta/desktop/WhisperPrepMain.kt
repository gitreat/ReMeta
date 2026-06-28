package com.mobimeta.desktop

import java.io.File

object WhisperPrepMain {
    @JvmStatic
    fun main(args: Array<String>) {
        if (args.size != 2) {
            printUsage()
            return
        }
        val inputDirectory = File(args[0])
        val outputDirectory = File(args[1])
        if (!inputDirectory.isDirectory) {
            System.err.println("Input directory ${args[0]} does not exist.")
            printUsage()
            return
        }
        if (!outputDirectory.isDirectory) {
            System.err.println("Output directory ${args[1]} does not exist.")
            printUsage()
            return
        }
        if (inputDirectory.canonicalFile == outputDirectory.canonicalFile) {
            System.err.println("Input and output directories cannot be the same.")
            printUsage()
            return
        }
        val runner = WhisperPrepRunner(
            inputDirectory,
            outputDirectory,
            input = { prompt ->
                print(prompt)
                readlnOrNull().orEmpty()
            },
            output = ::println,
        )
        val failures = runner.run()
        if (failures > 0) System.err.println("$failures file(s) failed.")
    }

    private fun printUsage() {
        System.err.println("Usage: ReMetaWhisperPrep <input directory> <output directory>")
    }
}
