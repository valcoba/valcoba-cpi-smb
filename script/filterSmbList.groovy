/*
 * Valcoba CPI SMB  -  filterSmbList.groovy  -  Version 1.0.0  (Scripts 2.x, Groovy 4)
 * Valcoba AG, Stefan Zimara  -  https://valcoba.com
 * https://github.com/valcoba/valcoba-cpi-smb  -  Apache License 2.0
 *
 * Filters the file list of the SMB adapter (operation List Objects), sorts it by date
 * and limits the number of files. Body in and out: XML.
 *
 * Rules, at least one is required. A file must meet all rules that are set:
 *   smb.files         regular expression for the file name, e.g. (?i)^invoice_.*\.xml$
 *   smb.minFileSize   minimum size in MB (inclusive), decimals allowed: 0.5
 *   smb.maxFileSize   maximum size in MB (exclusive)
 *   smb.olderThan     only files that have not changed for this number of minutes
 *   smb.readySuffix   only files with a ready file, e.g. .ok: order.xml with order.xml.ok or order.ok
 * Optional:
 *   smb.sort          newest (default) or oldest first
 *   smb.maxFiles      maximum number of files, default 200, 0 = no limit
 *   smb.orderMode     preserve (default): fields as delivered
 *                     unified: same field order for all files
 *
 * The script sets the properties smb.matches (files found) and smb.returned (files in the body).
 */
import com.sap.it.script.v2.api.Message
import groovy.xml.MarkupBuilder
import groovy.xml.XmlSlurper
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

def Message processData(Message message) {
    def p = message.getProperties()
    String regex = text(p.get("smb.files"))
    long min = megabytes(p.get("smb.minFileSize"), "smb.minFileSize")
    long max = megabytes(p.get("smb.maxFileSize"), "smb.maxFileSize")
    int limit = wholeNumber(p.get("smb.maxFiles"), "smb.maxFiles", 200)
    String sort = option(p.get("smb.sort"), "smb.sort", ["newest", "oldest"])
    String order = option(p.get("smb.orderMode"), "smb.orderMode", ["preserve", "unified"])

    int olderThan = wholeNumber(p.get("smb.olderThan"), "smb.olderThan", 0)
    String readySuffix = text(p.get("smb.readySuffix")).toLowerCase()
    if (!regex && min == 0 && max == 0 && olderThan == 0 && !readySuffix) {
        throw new IllegalArgumentException("Set at least one of the properties smb.files, smb.minFileSize, smb.maxFileSize, smb.olderThan or smb.readySuffix")
    }
    if (max > 0 && min >= max) {
        throw new IllegalArgumentException("smb.minFileSize must be smaller than smb.maxFileSize")
    }

    List<Map> files = readFiles(message).findAll { it.type?.equalsIgnoreCase("file") && !(it.objectName in [".", ".."]) }
    if (readySuffix) {
        Set names = files.collect { name(it) } as Set
        files = files.findAll {
            String n = name(it)
            int dot = n.lastIndexOf(".")
            !n.endsWith(readySuffix) && (names.contains(n + readySuffix) || (dot > 0 && names.contains(n.substring(0, dot) + readySuffix)))
        }
    }
    if (regex) {
        def pattern = java.util.regex.Pattern.compile(regex)
        files = files.findAll { pattern.matcher(it.objectName ?: "").find() }
    }
    if (min > 0 || max > 0) {
        files = files.findAll { long size = sizeOf(it); size >= min && (max == 0 || size < max) }
    }

    if (olderThan > 0) {
        Instant latest = Instant.now().minusSeconds(olderThan * 60L)
        files = files.findAll {
            Instant changed = modified(it)
            if (changed == Instant.EPOCH) { throw new IllegalStateException("No readable date (lastWriteTime) for file " + it.objectName) }
            changed.isBefore(latest)
        }
    }

    files = files.sort(false) { a, b -> modified(a) <=> modified(b) }
    if (sort == "newest") { files = files.reverse() }
    int matches = files.size()
    if (limit > 0) { files = files.take(limit) }

    message.setProperty("smb.matches", String.valueOf(matches))
    message.setProperty("smb.returned", String.valueOf(files.size()))
    def log = messageLogFactory?.getMessageLog(message)
    if (log != null) {
        log.addCustomHeaderProperty("SMB_Matches", String.valueOf(matches))
        if (files.size() < matches) { log.addCustomHeaderProperty("SMB_Returned", String.valueOf(files.size())) }
    }

    message.setBody(toXml(files, order == "unified"))
    return message
}

/** One map per file, with the fields in the order in which the adapter delivers them. */
List<Map> readFiles(Message message) {
    def root = new XmlSlurper(false, false).parse(message.getBody(java.io.Reader))
    def files = []
    root.file.each { f ->
        def fields = [:]
        f.children().each { fields[it.name()] = it.text() }
        files << fields
    }
    return files
}

String toXml(List<Map> files, boolean unified) {
    def allFields = files.collectMany { it.keySet() }.unique()
    def writer = new StringWriter()
    def xml = new MarkupBuilder(writer)
    xml.ListFiles {
        files.each { f ->
            xml.file {
                (unified ? allFields.findAll { f.containsKey(it) } : f.keySet()).each { name -> xml."$name"(f[name]) }
            }
        }
    }
    return writer.toString()
}

String name(Map file) { return text(file.objectName).toLowerCase() }

long sizeOf(Map file) {
    String value = text(file.endOfFile)
    if (!value.isLong()) { throw new IllegalStateException("No valid size (endOfFile) for file " + file.objectName) }
    return value.toLong()
}

/** Files without a readable date count as the oldest ones. */
Instant modified(Map file) {
    try {
        return Instant.from(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'GMT'").withZone(ZoneOffset.UTC).parse(text(file.lastWriteTime)))
    } catch (Exception ignored) {
        return Instant.EPOCH
    }
}

String text(Object value) { return value == null ? "" : value.toString().trim() }

long megabytes(Object value, String name) {
    String s = text(value)
    if (!s) { return 0L }
    if (!s.isBigDecimal() || s.toBigDecimal() < 0) { throw new IllegalArgumentException(name + " is not a valid number: " + s) }
    return (s.toBigDecimal() * 1048576G).longValue()
}

int wholeNumber(Object value, String name, int defaultValue) {
    String s = text(value)
    if (!s) { return defaultValue }
    if (!s.isInteger() || s.toInteger() < 0) { throw new IllegalArgumentException(name + " is not a valid number: " + s) }
    return s.toInteger()
}

String option(Object value, String name, List<String> allowed) {
    String s = text(value).toLowerCase()
    if (!s) { return allowed[0] }
    if (!(s in allowed)) { throw new IllegalArgumentException(name + " must be one of " + allowed.join(", ") + ", but is: " + s) }
    return s
}
