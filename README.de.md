![Valcoba CPI SMB](docs/images/banner.png)

# Valcoba CPI SMB

[English](README.md) | Deutsch

Eine Datei liegt im Ordner, und niemand holt sie ab. Kein Fehler, keine rote Nachricht, und ihr erfahrt es erst, wenn jemand die Bestellung vermisst. Dieses Paket für die SAP Cloud Integration prüft eure Windows-Freigaben (SMB) und meldet Dateien, die zu lange liegen.

- **Meldet liegen gebliebene Dateien:** `3 files have been waiting in incoming\orders for more than 60 minutes: invoice_1001.xml ...`
- **Wählt die richtigen Dateien aus:** nach Name, Grösse und Alter, oder erst dann, wenn die Ready-Datei da ist.
- **Hält die Reihenfolge ein:** älteste oder neueste zuerst, mit einer Obergrenze pro Lauf.

Es baut auf dem SMB-Adapter von SAP auf und ersetzt ihn nicht. Lesen, Archivieren und die Prüfung auf Duplikate erledigt der Sender-Adapter bereits gut.

## Brauche ich das?

| Aufgabe | Lösung |
| --- | --- |
| Dateien abholen, danach löschen oder archivieren | SMB-Sender-Adapter, ohne Script |
| Dateien melden, die niemand abholt | `reportWaitingFiles` |
| Nur Dateien über oder unter einer bestimmten Grösse | `filterSmbList` |
| Nur Dateien mit Ready-Datei, zum Beispiel `order.xml.ok` | `filterSmbList` |
| Die älteste Datei zuerst verarbeiten | `filterSmbList` |

## Liegen gebliebene Dateien melden

1. Legt in der Cloud Integration eine Script Collection mit der ID `Valcoba_CPI_SMB` an, ladet beide Dateien aus [script](script) hoch und deployt sie. Voraussetzung ist **Scripts 2.x**.
2. Baut diesen Integration Flow, einen pro Ordner:

   **Timer → Content Modifier → Request Reply (SMB, List Objects) → `filterSmbList` → `reportWaitingFiles` → End**

3. Setzt im Content Modifier diese Properties:

   ```
   smb.directory = incoming\orders
   smb.olderThan = 60
   smb.sort      = oldest
   ```

4. Wählt im SMB-Kanal die Operation **List Objects**, denselben Ordner und den Objekttyp **File**.

Liegt nichts herum, wird die Nachricht normal abgeschlossen. Liegen Dateien herum, schlägt sie mit einem klaren Text fehl. Den Rest übernimmt euer Alerting, zum Beispiel das aus unserem [Valcoba Integration Kit](https://github.com/valcoba/valcoba-integration-kit).

Wählt die Minuten so, dass die normale Abholung bis dahin mindestens zweimal gelaufen ist.

## Nur bestimmte Dateien abholen

`filterSmbList` liefert die Liste im gleichen Format wie der Adapter, nur kürzer. Teilt sie mit einem General Splitter bei `/ListFiles/file` auf und lest jede Datei mit **Read File**.

```
smb.files       = (?i)^invoice_.*\.xml$
smb.maxFileSize = 5
smb.sort        = oldest
smb.maxFiles    = 50
```

[Alle Einstellungen (Englisch)](docs/reference.md)

## Gut zu wissen

- Die Scripts werden automatisch mit unserem [CPI Groovy Tester](https://github.com/valcoba/v-cpi-groovy-tester) getestet und liefen auf der SAP Cloud Integration mit einer Beispielliste. **Der Test gegen eine echte Freigabe steht noch aus.** Prüft bitte den ersten Lauf bei euch, und eröffnet ein Issue, falls die Liste eures Adapters anders aussieht.
- Die Uhrzeit kommt vom Dateiserver. Geht dessen Uhr falsch, stimmt auch das Alter der Dateien nicht.
- Der Fehlertext enthält Dateinamen. Stehen darin bei euch Personendaten, setzt `smb.failOnFiles` auf `false` und verwendet nur die Anzahl aus `smb.waiting`.

## Support

Eröffnet ein Issue oder schreibt an sap.services@valcoba.com. Ihr habt Dateischnittstellen, die niemand so richtig im Blick hat? [Valcoba](https://valcoba.com) kümmert sich jeden Tag darum.

## Lizenz

[Apache License 2.0](LICENSE), Copyright 2026 Valcoba AG. Ohne Gewährleistung. Bitte vor dem produktiven Einsatz testen.
