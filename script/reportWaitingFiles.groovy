/*
 * Valcoba CPI SMB  -  reportWaitingFiles.groovy  -  Version 1.0.0  (Scripts 2.x, Groovy 4)
 * Valcoba AG, Stefan Zimara  -  https://valcoba.com
 * https://github.com/valcoba/valcoba-cpi-smb  -  Apache License 2.0
 *
 * Use it after filterSmbList with smb.olderThan. If the list still contains files, nobody has
 * picked them up in time: the script stops the message with a clear error, and your alerting
 * does the rest. Without files, the message is completed normally.
 *
 * Optional properties:
 *   smb.directory   name of the folder for the error text
 *   smb.failOnFiles false: no error, only the properties smb.waiting and smb.waitingText
 */
import com.sap.it.script.v2.api.Message
import groovy.xml.XmlSlurper

def Message processData(Message message) {
    def p = message.getProperties()
    def files = new XmlSlurper(false, false).parse(message.getBody(java.io.Reader)).file.collect {
        [name: it.objectName.text(), time: it.lastWriteTime.text()]
    }
    int total = Math.max(files.size(), (p.get("smb.matches")?.toString()?.isInteger() ? p.get("smb.matches").toString().toInteger() : 0))
    message.setProperty("smb.waiting", String.valueOf(total))
    if (total == 0) { return message }

    String age = p.get("smb.olderThan") ? " for more than " + p.get("smb.olderThan") + " minutes" : ""
    String folder = p.get("smb.directory") ? " in " + p.get("smb.directory") : ""
    def text = new StringBuilder(total == 1 ? "1 file has been waiting" : total + " files have been waiting").append(folder).append(age).append(": ")
    text << files.sort { it.time }.take(10).collect { it.name + " (" + it.time.take(16).replace("T", " ") + " UTC)" }.join(", ")
    if (total > 10) { text << " and " << (total - 10) << " more" }

    message.setProperty("smb.waitingText", text.toString())
    if (p.get("smb.failOnFiles")?.toString()?.trim()?.equalsIgnoreCase("false")) { return message }
    throw new IllegalStateException(text.toString())
}
