# Aegis: Active Erasure and Guarded Information Suite

Aegis is a JavaFX desktop and command-line student project for storage inspection, signature-based file recovery, disposable-file erasure, and local audit reporting. It is not a production sanitization or forensic certification tool.

## Run

Install JDK 17 or 21 and Maven. From the repository directory:

| Task | Command |
| --- | --- |
| Desktop | `mvn javafx:run` |
| CLI | `mvn compile exec:java "-Dexec.mainClass=com.aegis.Main" "-Dexec.args=--cli"` |
| Build and test | `mvn verify` |

Use ordinary user permissions for image-based testing. On Windows these Maven commands avoid the optional batch launcher's elevation prompt. Reading a live raw device can require OS permission.

## Features and limits

- **Inspect storage.** List detected physical drives, volumes and metadata. Listing a drive does not make it an erasure target.
- **Recover files.** Aegis reads a raw image or device, looks for supported file signatures and writes files to its working output folder during the scan, before export. For a live source, that folder must be on a different physical disk. Aegis blocks same-disk recovery or recovery when it cannot establish the disk mapping. If a raw scan fails, Aegis reports the error instead of copying visible files and calling that recovery. Carving can miss fragmented or overwritten files and may not preserve filenames.
- **Erase disposable files and images.** The image eraser accepts an existing regular image file, not a physical disk or volume. The separate file eraser is for explicitly selected disposable files. Overwriting a file does not prove that SSD flash remnants, snapshots, backups, or synced copies were removed. The profiles are for demonstration, not compliance certification.
- **Review the audit.** SHA-256 evidence digests, PDF reports and the local hash-linked log help document operations. The log is not immutable or externally anchored, and a PDF is not legal or compliance certification. Treat output files and reports as potentially sensitive.

## Try the sample demo

Use a fresh working copy with no outputs you need and leave the USB drive unplugged. Launch the CLI and choose the end-to-end system demonstration (option 5). It generates a synthetic image, carves files from it, overwrites that image and writes local reports. For the desktop demo, click **Sample Disk**, run the scan, preview the sample JPEG, and export to an empty folder. The desktop demo does not erase the source image.

## Session Activity

The desktop footer opens a temporary log of blocked, cancelled, failed and completed actions. Clear and Copy apply only to this session view. Recovery PDFs and the audit ledger are saved separately in the working folder. A saved file and a saved audit record are reported separately.
