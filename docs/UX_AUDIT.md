# Minnow UX review

Compared the v0.12.0 interface with the updated shared UI on Android and Windows using isolated data. The Windows review used 1024 x 640 and 1440 x 900 layouts. Android checks used a disposable emulator. The review covered empty and populated views, long names, board interactions, settings, loading and error states.

| Observed problem | Change |
| --- | --- |
| Linked collections pushed games below management actions and lacked ordinary Library previews. | Both browsers use the same card, board thumbnail, layout and replay controls. Source management has its own view. |
| Long opponents and actions were clipped. Search misses looked like an empty collection. | Cards allow wrapped titles. Empty states distinguish filtered results from a new Library. |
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

On Android use an isolated emulator profile. Repeat the Library, Recall, Survival, Analysis, editor, play, settings and Sync flows with representative games and long titles. Check phone scrolling and the keyboard separately. Loading and error fixtures illustrate UI states and do not verify live network behavior.
