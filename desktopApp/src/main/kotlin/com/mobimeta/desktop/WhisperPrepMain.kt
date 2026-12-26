package com.mobimeta.desktop

import java.io.File
import kotlin.system.exitProcess

object WhisperPrepMain {
    @JvmStatic
    fun main(args: Array<String>) {
        exitProcess(
            run(
                args,
                readLine = { prompt ->
                    print(prompt)
                    readlnOrNull()
                },
                output = ::println,
                errorOutput = System.err::println,
            ),
        )
    }

    /** Returns a process exit code: 0 success, 1 some files failed, 2 usage error. */
    fun run(
        args: Array<String>,
        readLine: (String) -> String?,
        output: (String) -> Unit,
        errorOutput: (String) -> Unit,
    ): Int {
        if (args.size != 2) {
            printUsage(errorOutput)
            return 2
        }
        val inputDirectory = File(args[0])
        val outputDirectory = File(args[1])
        if (!inputDirectory.isDirectory) {
            errorOutput("Input directory ${args[0]} does not exist.")
            printUsage(errorOutput)
            return 2
        }
        if (!outputDirectory.isDirectory) {
            errorOutput("Output directory ${args[1]} does not exist.")
            printUsage(errorOutput)
            return 2
        }
        if (inputDirectory.canonicalFile == outputDirectory.canonicalFile) {
            errorOutput("Input and output directories cannot be the same.")
            printUsage(errorOutput)
            return 2
        }
        val runner = WhisperPrepRunner(
            inputDirectory,
            outputDirectory,
            input = readLine,
            output = output,
        )
        val failures = runner.run()
        if (failures > 0) {
            errorOutput("$failures file(s) failed.")
            return 1
        }
        return 0
    }

    private fun printUsage(errorOutput: (String) -> Unit) {
        errorOutput("Usage: ReMetaWhisperPrep <input directory> <output directory>")
    }
}
