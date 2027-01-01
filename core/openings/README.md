# Chess openings

Vendored from [lichess-org/chess-openings](https://github.com/lichess-org/chess-openings/tree/468fab651fdf9d85683f1536b60a90c069b45c32) at revision 468fab651fdf9d85683f1536b60a90c069b45c32 under CC0. See COPYING.txt.

Replace all five TSVs together from one revision and update the revision and inventory test. The Gradle openingIndex task parses every line using Minnow, classifies each ply and packages the sorted index in the core JAR for both hosts. No downloads are needed during the build.
