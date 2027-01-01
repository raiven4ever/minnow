# Minnow UX review

Compared the v0.12.0 interface with the updated shared UI on Android and Windows using isolated data. The Windows review used 820 x 580, 1024 x 640 and 1440 x 900 layouts. Android checks used a disposable emulator, including a 360 x 640 dp layout at 120% font scale. The review covered empty and populated views, long names, board interactions, settings, loading and error states.

| Observed problem | Change |
| --- | --- |
| Linked collections pushed games below management actions and lacked ordinary Library previews. | Both browsers use the same card, board thumbnail, layout and replay controls. Source management has its own view. |
| Long opponents and actions were clipped. Search misses looked like an empty collection. | Cards allow wrapped titles. Empty states distinguish filtered results from a new Library. |
| Unlink left two Back controls on an otherwise blank page. | On success, return to the originating list. A failure keeps the editor available. |
| Next games opened near the bottom of the following page. | A new page resets its scroll position. Check Next and Previous with 55 linked games. |
| A long Trash list occupied the entire viewport and hid Restore all. | Restore all now precedes the scrollable grid. Test with 20 games and check that restoring them empties Trash. |
| Selection commands could disappear below the grid. | Selected items have an actions menu above the grid. |
| Values that opened another screen looked like plain text. | Shared disclosure controls identify navigation and editable choices. |
| Confirmation dialogs used inconsistent backgrounds and generic actions. | Dialogs use the shared palette and name the action, with destructive actions distinguished. |
| Recall engine editing could show the wrong engine. | The editor uses the compatible Recall choices and Stockfish default. |

## Repeat the Windows review

Use a Windows development machine with the installed Minnow engines. From the project root in PowerShell run

```powershell
New-Item -ItemType Directory -Force build/ux
Get-Content verification/ux/windows.txt | ForEach-Object { "after/windows/$_" } | Set-Content build/ux/routes.txt -Encoding utf8
$env:MINNOW_VISUAL_AUDIT = '1'
try {
    .\desktop\gradlew.bat -p desktop test --rerun --tests '*VisualAudit'
} finally {
    Remove-Item Env:MINNOW_VISUAL_AUDIT
}
```

Each row names a capture followed by actions separated by pipes. The harness creates a temporary profile for each row, renders the real workspace offscreen and saves PNGs under build/ux/after/windows. Compare with the corresponding original captures at the same size. Inspect text wrapping, accessible actions, board proportions and cancellation paths. Successful rendering alone cannot establish visual quality.

On Android use an isolated emulator profile. Repeat the Library, Recall, Survival, Analysis, editor, play, settings and Sync flows with representative games and long titles. Check phone scrolling and the keyboard separately. The Sync invitation, verification, paired and expired captures use example data with a nonfunctional QR code. Loading and error fixtures illustrate UI states and do not verify live network behavior.

## Follow-up verification

- The Windows route list covers 189 captures across Home, Library, Play, board editing, Analysis, Survival, Recall, Settings, engines and Sync. Most comparisons use 1024 x 640 and 1440 x 900. The minimum-size pass covers selected routes including promotion, end-of-attempt controls, import conflicts and Sync.
- With 55 linked games ordered newest first, the first three pages start with Robin 50, Robin 26 and Robin 2. Returning to the previous page on Android shows Robin 26 at the top again. The Windows route back from page two returns to Robin 50.
- In the Android fixture, 20 deleted and six active items became 26 active items after Restore all. The Windows capture also shows empty Trash after the action.
- Successful unlink returns to Collections on both platforms, and to the linked list when opened from Windows Settings. Android checks also covered promotion cancellation, knight promotion, local network permission dismissal and returning from the file picker.
- The review used test profiles. Live account imports, camera hardware and real-device network pairing were outside the visual fixtures. Pairing behavior was checked separately by the automated sync tests.
