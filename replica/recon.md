# Recon map: Document Scanner - PDF Creator (Android, with iOS notes)

Scope: the core loop (scan, clean up, save as PDF, organise, share). Sync, OCR and PDF tools are second wave.
For: assumed to be a product to publish under a new brand. To be confirmed.
Date: 2026-12-28

Target assumed: `com.cv.docscanner` by Lufick. Several unrelated apps share this name.

**Evidence limit:** built from public pages only. The app was not installed or used. Screen layouts,
click counts and most empty/loading/error states are inferred and need checking on a phone.

## Sources

| # | source | URL | notes |
| --- | --- | --- | --- |
| 1 | Google Play | https://play.google.com/store/apps/details?id=com.cv.docscanner | features, rating, reviews. Stored copy from 2026-10-15 |
| 2 | Apple App Store | https://apps.apple.com/us/app/document-scanner-pdf-creator/id1560570003 | features, prices, version history |
| 3 | Help center | https://cvinfotech.zendesk.com/hc/en-us/categories/115000212492-Doc-Scanner | article titles; only part of each section was listed |
| 4 | Pricing FAQ | https://cvinfotech.zendesk.com/hc/en-us/articles/4407771777805 | quarterly, yearly, lifetime |
| 5 | Trial FAQ | https://cvinfotech.zendesk.com/hc/en-us/articles/4407771681421 | no trial (article dated 2021) |
| 6 | Storage FAQ | https://cvinfotech.zendesk.com/hc/en-us/articles/17090802645913 | local folder is the main store |
| 7 | Sync folder FAQ | https://cvinfotech.zendesk.com/hc/en-us/articles/17090742160153 | cloud layout differs from app folders |
| 8 | AppMagic | https://appmagic.rocks/google-play/document-scanner-by-lufick/com.cv.docscanner/ | May 2026 changelog |
| 9 | SwadeshiApps (third party) | https://swadeshiapps.com/utilities/docscanner | scan modes, India price range. Lower confidence |

## The original at a glance

- Play: 4.6 stars, about 2.92M reviews, 50M+ downloads, contains ads.
- iOS: 4.8 stars, about 1.6K ratings. US in-app prices: $7.99 for 3 months, $19.99 a year, $99.99 lifetime remove-ads.
- Conflict: the Play description says OCR is "coming in a future update"; the App Store and source 9 list it as present.

## Core loop

Point the phone at paper, get a clean multi-page PDF, share it.

## Screens (inferred)

| ID | screen | how to reach | purpose | key components | states to build |
| --- | --- | --- | --- | --- | --- |
| S01 | Home / library | launch | folders and documents, pinned on top | list/grid, scan button, search, sort | empty, filled, multi-select |
| S02 | Camera capture | scan button | shoot one or many pages | mode switch, shutter, flashlight, gallery import | permission denied, low light, batch count |
| S03 | Crop | after capture | adjust page corners | corner handles, rotate, apply to all | auto-detected, not detected |
| S04 | Enhance | after crop | filter the page | filter strip, apply to all | processing, filled, premium locked |
| S05 | Document detail | tap a document | manage pages | page grid, reorder, add page, share | filled, multi-select |
| S06 | Page viewer / editor | tap a page | annotate | signature, erase, highlight, watermark | editing, unsaved |
| S07 | Signature | from S06 | draw or capture, then place | canvas, saved signatures, opacity | empty, saved |
| S08 | Export / share | share button | PDF or JPEG, size, password | format picker, page size, compression | exporting, error |
| S09 | PDF tools | home menu | merge, split, compress, PDF to image | tool grid, file picker | empty, processing, error |
| S10 | OCR result | OCR action | copy or save text | text view, copy, save .txt | processing, no text found |
| S11 | QR / barcode | scan mode or menu | read and create codes | viewfinder, result sheet, generator | no code, result |
| S12 | Search | home | by folder, page name, OCR text | grouped results | no results, filled |
| S13 | Settings | home menu | scan quality, default filter, default folder, language, lock | settings list with search | filled |
| S14 | Cloud sync | settings | Google Drive / Dropbox backup | account, sync status | signed out, syncing, failed |
| S15 | Paywall | locked feature | sell premium | plan cards, restore purchase | loading, purchased, payment failed |

## Flows (tap counts are estimates)

    F01 Scan to shared PDF
        S01 -> S02 -> S03 -> S04 -> S05 -> S08
        happy path taps: about 6-7
        edge: edges not found, camera denied, storage full
    F02 Scan many pages into one document
        S01 -> S02 (repeat) -> S03 -> S04 -> S05
        edge: reorder, retake one page, crash mid-batch
    F03 Import photos and make a PDF
        S01 -> S02 gallery -> S03 -> S04 -> S05
    F04 Sign a document
        S05 -> S06 -> S07 -> S06 -> S08
    F05 Find an old document
        S01 -> S12 -> S05
    F06 Merge or split PDFs
        S01 -> S09 -> file picker -> result
    F07 Extract text
        S05 -> S10
    F08 Upgrade
        any locked feature -> S15 -> store billing

## Components

| component | variants | states | used on |
| --- | --- | --- | --- |
| Scan button | primary floating | default, pressed | S01, S05 |
| Document card | list, grid, folder | selected, pinned, locked | S01, S12 |
| Page thumbnail | numbered | selected, dragging | S05 |
| Crop frame | 4 corners | auto, manual | S03 |
| Filter strip | free, premium | selected, locked | S04 |
| Bottom sheet | actions, export | open, closed | S05, S08 |
| Progress indicator | bar, spinner | running, failed | S04, S08, S09, S10 |
| Plan card | quarterly, yearly, lifetime | selected | S15 |

## Inferred data model

    Folder     id, parent_id, name, color, locked
               evidence: folders and subfolders, folder colour. confidence: high
    Document   id, folder_id, name, pinned, created_at, updated_at
               evidence: S01, pinned documents. confidence: high
    Page       id, document_id, position, original_image, processed_image,
               crop_points, filter, ocr_text
               evidence: reorder, re-crop, OCR search. confidence: medium
    Signature  id, image, created_at          confidence: medium
    Settings   scan_quality, default_filter, default_folder, language, lock
               confidence: medium
    SyncState  item_id, provider, remote_id, last_synced_at, status   confidence: guess
    Entitlement plan, expires_at, source (store)                      confidence: medium

Relationships: Folder 1-n Folder, Folder 1-n Document, Document 1-n Page.
Storage is local-first: the original keeps files in a folder on the phone.

## Feature matrix

See `features.csv`. Must: 12, should: 18, could: 12 (excluding skip), skip: 1 (fax).

## Out of scope

- Their name, icon, artwork, store copy and filter presets. Make your own.
- Fax: needs a paid fax provider.
- Their user base, ratings and store ranking.

## Size

Screens 15, flows 8, entities 7. **Size: M (a few weeks)** for the must-haves; L with sync, OCR in
several scripts and all PDF tools.

Hard parts:
1. Reliable edge detection and perspective correction across lighting and backgrounds.
2. Image processing and large multi-page PDFs on cheap phones without running out of memory.
3. Cloud sync across devices without losing or duplicating pages.

## Openings seen (not yet researched properly)

- A reviewer wants a descending sort option because multi-page scans come out reversed.
- A third-party review reports ads interrupting scans and crashes on large batches.
- The Play data safety section says data can't be deleted. A local-only, no-account, no-ad scanner would differ clearly.
