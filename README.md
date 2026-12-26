![Valcoba CPI SMB](docs/images/banner.png)

# Valcoba CPI SMB

English | [Deutsch](README.de.md)

A file is waiting in a folder and nobody picks it up. No error, no failed message, and you hear about it when someone misses the order. This package for SAP Cloud Integration checks your Windows shares (SMB) and reports files that have been waiting for too long.

- **Reports stuck files:** `3 files have been waiting in incoming\orders for more than 60 minutes: invoice_1001.xml ...`
- **Picks the right files:** by name, size and age, or only when the ready file has arrived.
- **Keeps the order:** oldest or newest first, with an upper limit per run.

It builds on the SMB adapter from SAP and does not replace it. Reading, archiving and checking for duplicates is what the sender adapter already does well.

## Do I need this?

| Task | Solution |
| --- | --- |
| Pick up files, then delete or archive them | SMB sender adapter, no script |
| Report files that nobody picks up | `reportWaitingFiles` |
| Only files above or below a certain size | `filterSmbList` |
| Only files with a ready file, such as `order.xml.ok` | `filterSmbList` |
| Process the oldest file first | `filterSmbList` |

## Report files that are stuck

1. Create a script collection in SAP Cloud Integration with the ID `Valcoba_CPI_SMB`, upload both files from [script](script) and deploy it. You need **Scripts 2.x**.
2. Build this integration flow, one per folder:

   **Timer → Content Modifier → Request Reply (SMB, List Objects) → `filterSmbList` → `reportWaitingFiles` → End**

3. Set these properties in the Content Modifier:

   ```
   smb.directory = incoming\orders
   smb.olderThan = 60
   smb.sort      = oldest
   ```

4. In the SMB channel, choose the operation **List Objects**, the same directory and the object type **File**.

If nothing is waiting, the message is completed. If files are waiting, it fails with a clear text. Your alerting does the rest, for example the one from our [Valcoba Integration Kit](https://github.com/valcoba/valcoba-integration-kit).

Choose the minutes so that your normal pickup has run at least twice by then.

## Only pick up certain files

`filterSmbList` returns the list in the same format as the adapter, just shorter. Split it with a General Splitter at `/ListFiles/file` and read each file with **Read File**.

```
smb.files       = (?i)^invoice_.*\.xml$
smb.maxFileSize = 5
smb.sort        = oldest
smb.maxFiles    = 50
```

[All settings](docs/reference.md)

## Good to know

- The scripts are tested automatically with our [CPI Groovy Tester](https://github.com/valcoba/v-cpi-groovy-tester) and have run on SAP Cloud Integration with a sample list. **The test against a real share is still open.** Please check the first run on your system, and open an issue if the list from your adapter looks different.
- The time comes from the file server. If its clock is wrong, the age of the files is wrong too.
- The error text contains file names. If yours contain personal data, set `smb.failOnFiles` to `false` and use only the number in `smb.waiting`.

## Support

Open an issue or write to sap.services@valcoba.com. You have file interfaces that nobody really keeps an eye on? [Valcoba](https://valcoba.com) takes care of that every day.

## License

[Apache License 2.0](LICENSE), Copyright 2026 Valcoba AG. Provided as is, without warranty. Please test before productive use.
