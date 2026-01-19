# VidImgConv - Native Android Media Converter

## Project Structure
- `com.vk.conv.ui`: Contains UI components (Activity, ViewModel, Adapter) following MVVM.
- `com.vk.conv.service`: Contains `ConversionService` (Foreground Service) to ensure process survival.
- `com.vk.conv.data`: Contains `MediaItem` model and `MediaRepository` singleton for state management.
- `com.vk.conv.utils`: 
    - `FFmpegExecutor`: Encapsulates FFmpeg command logic.
    - `FileUtils`: Handling SAF URIs and file operations.

## Key Design Decisions
1. **Foreground Service**: Used for all conversions to guarantee execution even if the app blocks or screen turns off. Using `FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING` for Android 14 compatibility.
2. **FFmpeg Execution**: Commands are executed sequentially in the service to prevent resource exhaustion (OOM). 
3. **Repository Pattern**: `MediaRepository` holds the state in a `StateFlow`, allowing the UI to be purely reactive.
4. **SAF Integration**: Uses `OpenMultipleDocuments` for import and `OpenDocumentTree` for export to comply with scoped storage rules effectively.
5. **Two-Pass Encoding**: Implemented locally in `FFmpegExecutor` to strictly enforce the file size limit for videos.

## FFmpeg Commands Implemented

### Video Conversion (Two-Pass)
**Pass 1:**
```bash
ffmpeg -y -i <input> -c:v libx264 -b:v <calc_bitrate> -r 29 -vf scale='min(1920,iw)':-2 -pass 1 -passlogfile <log_prefix> -an -f null /dev/null
```

**Pass 2:**
```bash
ffmpeg -y -i <input> -c:v libx264 -b:v <calc_bitrate> -r 29 -vf scale='min(1920,iw)':-2 -pix_fmt yuv420p -pass 2 -passlogfile <log_prefix> -c:a aac -b:a 128k -movflags +faststart <output>
```

**Bitrate Calculation:**
`video_bitrate = (50MB * 8 / duration) - 128kbps`

### Image Conversion
```bash
ffmpeg -y -i <input> -vf scale='min(1920,iw)':-1 -q:v <quality> -map_metadata -1 <output>
```
*Iterates quality (q:v) from 2 to 31 until size <= 5MB.*
