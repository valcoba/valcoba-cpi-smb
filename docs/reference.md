# Reference

All settings are exchange properties. Both scripts use the function `processData` and Scripts 2.x (Groovy 4).

## filterSmbList

Body in and out: the XML list of the SMB receiver adapter, operation **List Objects**. Folders are removed.

At least one rule is required. A file must meet all rules that are set.

| Rule | Meaning |
| --- | --- |
| `smb.files` | Regular expression for the file name, for example `(?i)^invoice_.*\.xml$`. `.` means all files. |
| `smb.minFileSize` | Minimum size in MB (inclusive). Decimals are allowed: `0.5` |
| `smb.maxFileSize` | Maximum size in MB (exclusive) |
| `smb.olderThan` | Only files that have not changed for this number of minutes |
| `smb.readySuffix` | Only files with a ready file. With `.ok`, `order.xml` needs `order.xml.ok` or `order.ok`. The ready files themselves are removed from the list. |

| Option | Default | Meaning |
| --- | --- | --- |
| `smb.sort` | `newest` | `newest` or `oldest` first, by last change |
| `smb.maxFiles` | `200` | Maximum number of files, `0` = no limit |
| `smb.orderMode` | `preserve` | `preserve`: fields as delivered. `unified`: same field order for all files |

The script sets `smb.matches` (files found) and `smb.returned` (files in the body). The number of files found is also shown in the monitoring as `SMB_Matches`.

If you use `smb.readySuffix`, the file name in the SMB channel must include the ready files, so use `*`.

## reportWaitingFiles

Use it after `filterSmbList` with `smb.olderThan`.

| Property | Meaning |
| --- | --- |
| `smb.directory` | Name of the folder for the error text |
| `smb.failOnFiles` | `false`: no error, only the two properties below |

The script sets `smb.waiting` (number of files) and `smb.waitingText` (the text with up to 10 file names).

## Expected list format

```xml
<ListFiles>
  <file>
    <objectName>invoice_1001.xml</objectName>
    <type>file</type>
    <endOfFile>2048</endOfFile>
    <lastWriteTime>2026-12-20T06:15:00.000GMT</lastWriteTime>
  </file>
</ListFiles>
```

Further fields are kept. SAP does not document this format. If a size or a date cannot be read and a rule needs it, the script stops with an error instead of skipping the file silently.
