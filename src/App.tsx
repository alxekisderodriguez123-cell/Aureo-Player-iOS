import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowDown,
  ArrowUp,
  Battery,
  ChevronDown,
  ChevronRight,
  Clock,
  Crosshair,
  Disc3,
  Download,
  Edit3,
  Eye,
  FileAudio,
  FolderOpen,
  FolderPlus,
  GripVertical,
  Hand,
  Headphones,
  Heart,
  Home,
  Image as ImageIcon,
  Info,
  ListMusic,
  ListPlus,
  LockOpen,
  Maximize2,
  MoreVertical,
  Music2,
  Pause,
  Play,
  Plus,
  RefreshCw,
  Repeat,
  Repeat1,
  RotateCcw,
  RotateCw,
  Search,
  Settings,
  Shuffle,
  SkipBack,
  SkipForward,
  SlidersHorizontal,
  Smartphone,
  Sparkles,
  Sun,
  Trash2,
  Upload,
  Video,
  Volume2,
  Waves,
  X,
} from 'lucide-react';
import {
  ACCENT_OPTIONS,
  EQ_FREQUENCIES,
  EQ_PRESETS,
  INITIAL_PLAYLISTS,
  INITIAL_TRACKS,
  INITIAL_VIDEOS,
  formatTime,
} from './data/catalog';
import { audioEngine } from './audioEngine';
import { VisualizerCanvas } from './components/VisualizerCanvas';
import { RotaryKnob } from './components/RotaryKnob';
import {
  compressImageFileToDataUrl,
  extractAmbientColorsFromImage,
} from './utils/id3Parser';
import {
  AppearanceSettings,
  DurationFilter,
  EqualizerConfig,
  GestureSensitivity,
  MotionIntensity,
  NavSection,
  PlaybackSettings,
  PlaylistItem,
  RepeatMode,
  SortKey,
  ThemeMode,
  TrackItem,
  VideoMediaItem,
  VisualizerMode,
} from './types';

function loadStored<T>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(key);
    return raw ? (JSON.parse(raw) as T) : fallback;
  } catch {
    return fallback;
  }
}

const DEFAULT_APPEARANCE: AppearanceSettings = {
  customBgDataUrl: null,
  bgBlur: 0.35,
  bgDim: 0.42,
  bgBrightness: 1.0,
  cardOpacity: 0.72,
  glassBlur: 0.72,
  animationsEnabled: true,
  motionIntensity: 'full',
  reducedMotion: false,
  batterySaver: false,
  hapticsEnabled: true,
  artworkAnimation: true,
  dynamicBackground: true,
  lightingEffects: true,
  visualizerEnabled: true,
  gestureSensitivity: 'medium',
};

const DEFAULT_PLAYBACK_SETTINGS: PlaybackSettings = {
  crossfadeSec: 0,
  gapless: true,
  resumeOnStart: true,
  queueBehavior: 'replace',
  autoScanOnStart: true,
};

export default function App() {
  // Biblioteca y estado persistente
  const [tracks, setTracks] = useState<TrackItem[]>(INITIAL_TRACKS);
  const [videos, setVideos] = useState<VideoMediaItem[]>(INITIAL_VIDEOS);
  const [playlists, setPlaylists] = useState<PlaylistItem[]>(() =>
    loadStored('luma_playlists', INITIAL_PLAYLISTS)
  );
  const [favoriteIds, setFavoriteIds] = useState<string[]>(() =>
    loadStored('luma_favorites', ['night-dreams', 'skyborn'])
  );
  const [historyIds, setHistoryIds] = useState<string[]>(() =>
    loadStored('luma_history', ['night-dreams', 'neon-lights', 'skyborn'])
  );

  // Apariencia y preferencias
  const [themeMode, setThemeMode] = useState<ThemeMode>(() =>
    loadStored<ThemeMode>('luma_theme', 'dark')
  );
  const [isDarkEffective, setIsDarkEffective] = useState<boolean>(true);
  const [accentId, setAccentId] = useState<string>(() =>
    loadStored('luma_accent', 'sky')
  );
  const [appearance, setAppearance] = useState<AppearanceSettings>(() => ({
    ...DEFAULT_APPEARANCE,
    ...loadStored<Partial<AppearanceSettings>>('luma_appearance', DEFAULT_APPEARANCE),
  }));
  const [playbackSettings, setPlaybackSettings] = useState<PlaybackSettings>(() =>
    loadStored<PlaybackSettings>('luma_playback_settings', DEFAULT_PLAYBACK_SETTINGS)
  );
  const [visualizerMode, setVisualizerMode] = useState<VisualizerMode>(() =>
    loadStored<VisualizerMode>('luma_viz', 'spectrum')
  );
  const [backgroundPlayback, setBackgroundPlayback] = useState<boolean>(() =>
    loadStored('luma_bg_play', true)
  );
  const [notificationsEnabled, setNotificationsEnabled] = useState<boolean>(() =>
    loadStored('luma_notif', true)
  );
  const [eqConfig, setEqConfig] = useState<EqualizerConfig>(() =>
    loadStored<EqualizerConfig>('luma_eq', {
      enabled: true,
      preset: 'Personalizado',
      bandsDb: EQ_PRESETS.Personalizado,
      bassBoost: 35,
      effect3D: 30,
    })
  );

  // Navegación y filtros
  const [section, setSection] = useState<NavSection>('home');
  const [musicTab, setMusicTab] = useState<'songs' | 'albums' | 'artists'>('songs');
  const [searchQuery, setSearchQuery] = useState('');
  const [sortBy, setSortBy] = useState<SortKey>('recent');
  const [sortAsc, setSortAsc] = useState<boolean>(false);
  const [durationFilter, setDurationFilter] = useState<DurationFilter>('all');
  const [onlyFavorites, setOnlyFavorites] = useState(false);
  const [selectedPlaylistId, setSelectedPlaylistId] = useState<string | null>(null);
  const [mobilePlayerOpen, setMobilePlayerOpen] = useState(false);
  const [showLyrics, setShowLyrics] = useState(false);
  const [sleepDialogOpen, setSleepDialogOpen] = useState(false);
  const [aboutDialogOpen, setAboutDialogOpen] = useState(false);
  const [duplicatesDialogOpen, setDuplicatesDialogOpen] = useState(false);
  const [newPlaylistName, setNewPlaylistName] = useState('');
  const [creatingPlaylist, setCreatingPlaylist] = useState(false);
  const [renamingPlaylist, setRenamingPlaylist] = useState<PlaylistItem | null>(null);
  const [renameText, setRenameText] = useState('');
  const [playlistPickerTrackId, setPlaylistPickerTrackId] = useState<string | null>(null);
  const [openTrackMenuId, setOpenTrackMenuId] = useState<string | null>(null);
  const [infoTrack, setInfoTrack] = useState<TrackItem | null>(null);
  const [editingTrack, setEditingTrack] = useState<TrackItem | null>(null);
  const [editTitle, setEditTitle] = useState('');
  const [editArtist, setEditArtist] = useState('');
  const [editAlbum, setEditAlbum] = useState('');
  const [statusNotice, setStatusNotice] = useState<string | null>(null);
  const [mediaPermissionPrompted, setMediaPermissionPrompted] = useState<boolean>(() =>
    loadStored('luma_media_prompted', false)
  );
  const [audioPermGranted, setAudioPermGranted] = useState<boolean>(() =>
    loadStored('luma_audio_perm', false)
  );
  const [videoPermGranted, setVideoPermGranted] = useState<boolean>(() =>
    loadStored('luma_video_perm', false)
  );
  const [permissionPromptOpen, setPermissionPromptOpen] = useState<boolean>(
    () => !loadStored('luma_media_prompted', false) && !loadStored('luma_audio_perm', false) && !loadStored('luma_video_perm', false)
  );
  const [appPermissionsDialogOpen, setAppPermissionsDialogOpen] = useState(false);
  const [isScanningLibrary, setIsScanningLibrary] = useState(false);

  // Reproducción
  const [queueIds, setQueueIds] = useState<string[]>(() =>
    loadStored('luma_queue', INITIAL_TRACKS.map((t) => t.id))
  );
  const [currentTrackId, setCurrentTrackId] = useState<string>(
    () => loadStored('luma_last_track', INITIAL_TRACKS[0].id)
  );
  const [activeVideo, setActiveVideo] = useState<VideoMediaItem | null>(null);
  const [videoMinimized, setVideoMinimized] = useState(false);
  const [isPlaying, setIsPlaying] = useState(false);
  const [currentTime, setCurrentTime] = useState(0);
  const [duration, setDuration] = useState(INITIAL_TRACKS[0].durationSec);
  const [volume, setVolume] = useState(0.85);
  const [shuffle, setShuffle] = useState(false);
  const [repeat, setRepeat] = useState<RepeatMode>('off');
  const [sleepRemainingSec, setSleepRemainingSec] = useState(0);
  const [ambientColors, setAmbientColors] = useState<{ primary: string; secondary: string } | null>(null);
  const [swipeDragX, setSwipeDragX] = useState(0);
  const [trackSlideDir, setTrackSlideDir] = useState<'next' | 'prev'>('next');
  const [coverModalOpen, setCoverModalOpen] = useState(false);
  const [seekingTime, setSeekingTime] = useState<number | null>(null);
  const [tempHighlightId, setTempHighlightId] = useState<string | null>(null);
  const [dragQueueIdx, setDragQueueIdx] = useState<number | null>(null);

  const audioElRef = useRef<HTMLAudioElement | null>(null);
  const videoElRef = useRef<HTMLVideoElement | null>(null);
  const videoContainerRef = useRef<HTMLDivElement | null>(null);
  const bgPickerRef = useRef<HTMLInputElement | null>(null);
  const trackCoverPickerRef = useRef<HTMLInputElement | null>(null);
  const playlistImportRef = useRef<HTMLInputElement | null>(null);
  const coverTargetTrackIdRef = useRef<string | null>(null);
  const pointerStartXRef = useRef<number | null>(null);
  const pointerDraggedRef = useRef<boolean>(false);
  const miniStartYRef = useRef<number | null>(null);
  const queueRowRefs = useRef<Record<string, HTMLDivElement | null>>({});

  const accent = useMemo(
    () => ACCENT_OPTIONS.find((a) => a.id === accentId) ?? ACCENT_OPTIONS[0],
    [accentId]
  );

  const currentTrack = useMemo(
    () => tracks.find((t) => t.id === currentTrackId) ?? tracks[0],
    [tracks, currentTrackId]
  );

  const effectiveAnimations =
    appearance.animationsEnabled && !appearance.reducedMotion && !appearance.batterySaver;
  const effectiveBlur = appearance.batterySaver ? 0 : appearance.glassBlur;
  const effectiveLighting = appearance.lightingEffects && !appearance.batterySaver;
  const effectiveDynamicBg = appearance.dynamicBackground && !appearance.batterySaver;
  const effectiveVisualizer = appearance.visualizerEnabled && !appearance.batterySaver;
  const effectiveArtworkAnim =
    appearance.artworkAnimation && !appearance.reducedMotion && !appearance.batterySaver;

  const triggerHaptic = (ms = 12) => {
    if (!appearance.hapticsEnabled || appearance.batterySaver) return;
    if (typeof navigator !== 'undefined' && typeof navigator.vibrate === 'function') {
      navigator.vibrate(ms);
    }
  };

  const triggerTempHighlight = (id: string) => {
    setTempHighlightId(id);
    window.setTimeout(() => {
      setTempHighlightId((prev) => (prev === id ? null : prev));
    }, 650);
  };

  const showNotice = (msg: string) => {
    setStatusNotice(msg);
    window.setTimeout(() => {
      setStatusNotice((prev) => (prev === msg ? null : prev));
    }, 3200);
  };

  // Tema Claro / Oscuro / Automático
  useEffect(() => {
    const root = document.documentElement;
    const media = window.matchMedia('(prefers-color-scheme: dark)');
    const apply = () => {
      const useDark = themeMode === 'dark' || (themeMode === 'auto' && media.matches);
      root.classList.toggle('dark', useDark);
      setIsDarkEffective(useDark);
    };
    apply();
    media.addEventListener('change', apply);
    return () => media.removeEventListener('change', apply);
  }, [themeMode]);

  useEffect(() => {
    const root = document.documentElement;
    root.setAttribute('data-animations', appearance.animationsEnabled ? 'on' : 'off');
    root.setAttribute('data-motion', appearance.reducedMotion ? 'reduced' : appearance.motionIntensity);
    root.setAttribute('data-battery', appearance.batterySaver ? 'on' : 'off');
    root.setAttribute('data-lighting', effectiveLighting ? 'on' : 'off');

    const blurScale = appearance.batterySaver ? 0 : appearance.glassBlur;
    root.style.setProperty('--luma-blur-row', `${Math.round(12 * blurScale)}px`);
    root.style.setProperty('--luma-blur-card', `${Math.round(24 * blurScale)}px`);
    root.style.setProperty('--luma-blur-dock', `${Math.round(34 * blurScale)}px`);
    root.style.setProperty('--luma-blur-modal', `${Math.round(38 * blurScale)}px`);

    const motionMs =
      !appearance.animationsEnabled || appearance.batterySaver
        ? 1
        : appearance.reducedMotion
        ? 120
        : appearance.motionIntensity === 'minimal'
        ? 140
        : appearance.motionIntensity === 'balanced'
        ? 220
        : 320;
    root.style.setProperty('--luma-motion-ms', `${motionMs}ms`);
  }, [
    appearance.animationsEnabled,
    appearance.reducedMotion,
    appearance.motionIntensity,
    appearance.batterySaver,
    appearance.glassBlur,
    effectiveLighting,
  ]);

  // Persistencia local
  useEffect(() => {
    localStorage.setItem('luma_playlists', JSON.stringify(playlists));
  }, [playlists]);
  useEffect(() => {
    localStorage.setItem('luma_favorites', JSON.stringify(favoriteIds));
  }, [favoriteIds]);
  useEffect(() => {
    localStorage.setItem('luma_history', JSON.stringify(historyIds));
  }, [historyIds]);
  useEffect(() => {
    localStorage.setItem('luma_theme', JSON.stringify(themeMode));
  }, [themeMode]);
  useEffect(() => {
    localStorage.setItem('luma_accent', JSON.stringify(accentId));
  }, [accentId]);
  useEffect(() => {
    try {
      localStorage.setItem('luma_appearance', JSON.stringify(appearance));
    } catch {
      // Ignora si el almacenamiento está lleno
    }
  }, [appearance]);
  useEffect(() => {
    localStorage.setItem('luma_playback_settings', JSON.stringify(playbackSettings));
  }, [playbackSettings]);
  useEffect(() => {
    localStorage.setItem('luma_viz', JSON.stringify(visualizerMode));
  }, [visualizerMode]);
  useEffect(() => {
    localStorage.setItem('luma_bg_play', JSON.stringify(backgroundPlayback));
  }, [backgroundPlayback]);
  useEffect(() => {
    localStorage.setItem('luma_notif', JSON.stringify(notificationsEnabled));
  }, [notificationsEnabled]);
  useEffect(() => {
    localStorage.setItem('luma_eq', JSON.stringify(eqConfig));
    audioEngine.applyEqualizer(eqConfig);
  }, [eqConfig]);
  useEffect(() => {
    localStorage.setItem('luma_queue', JSON.stringify(queueIds));
  }, [queueIds]);
  useEffect(() => {
    localStorage.setItem('luma_last_track', JSON.stringify(currentTrackId));
  }, [currentTrackId]);
  useEffect(() => {
    localStorage.setItem('luma_media_prompted', JSON.stringify(mediaPermissionPrompted));
  }, [mediaPermissionPrompted]);
  useEffect(() => {
    localStorage.setItem('luma_audio_perm', JSON.stringify(audioPermGranted));
  }, [audioPermGranted]);
  useEffect(() => {
    localStorage.setItem('luma_video_perm', JSON.stringify(videoPermGranted));
  }, [videoPermGranted]);

  useEffect(() => {
    audioEngine.setVolume(volume);
    if (audioElRef.current) audioElRef.current.volume = volume;
    if (videoElRef.current) videoElRef.current.volume = volume;
  }, [volume]);

  const activeTitle = activeVideo ? activeVideo.title : currentTrack?.title ?? 'Luma Player';
  const activeSubtitle = activeVideo
    ? videoMinimized
      ? `${activeVideo.folder} · Audio en segundo plano`
      : `${activeVideo.folder} · Vídeo`
    : currentTrack?.artist ?? 'XanderAI';
  const activeCover = activeVideo ? activeVideo.posterUrl : currentTrack?.coverUrl ?? '';

  // Iluminación ambiental dinámica extraída de la portada
  useEffect(() => {
    let cancelled = false;
    void extractAmbientColorsFromImage(activeCover).then((colors) => {
      if (!cancelled) setAmbientColors(colors);
    });
    return () => {
      cancelled = true;
    };
  }, [activeCover]);

  // Bucle de progreso para pistas generadas y vídeo demo
  useEffect(() => {
    if (!isPlaying) return;
    const isUsingHtmlAudio =
      !activeVideo && currentTrack?.sourceType === 'file' && currentTrack.fileUrl;
    const isUsingHtmlVideo =
      activeVideo && activeVideo.sourceType === 'file' && activeVideo.fileUrl;
    if (isUsingHtmlAudio || isUsingHtmlVideo) return;

    const timer = window.setInterval(() => {
      setCurrentTime((prev) => {
        const next = prev + 0.25;
        if (next >= duration) {
          handleTrackEnded();
          return 0;
        }
        return next;
      });
    }, 250);
    return () => clearInterval(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [isPlaying, duration, activeVideo, currentTrack, repeat, shuffle, queueIds]);

  // Temporizador de apagado
  useEffect(() => {
    if (sleepRemainingSec <= 0) return;
    const timer = window.setInterval(() => {
      setSleepRemainingSec((prev) => {
        if (prev <= 1) {
          pausePlayback();
          return 0;
        }
        return prev - 1;
      });
    }, 1000);
    return () => clearInterval(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [sleepRemainingSec]);

  const recordHistory = (id: string) => {
    setHistoryIds((prev) => [id, ...prev.filter((x) => x !== id)].slice(0, 24));
  };

  const pausePlayback = () => {
    audioEngine.stopSynth();
    audioElRef.current?.pause();
    videoElRef.current?.pause();
    setIsPlaying(false);
  };

  const startTrack = (track: TrackItem, customQueue?: string[]) => {
    setActiveVideo(null);
    setVideoMinimized(false);
    setCurrentTrackId(track.id);
    if (customQueue) {
      setQueueIds(customQueue);
    } else if (playbackSettings.queueBehavior === 'next') {
      setQueueIds((prev) => {
        const clean = prev.filter((id) => id !== track.id);
        const curIdx = clean.indexOf(currentTrackId);
        if (curIdx === -1) return [track.id, ...clean];
        const copy = [...clean];
        copy.splice(curIdx + 1, 0, track.id);
        return copy;
      });
    } else if (!queueIds.includes(track.id)) {
      setQueueIds((prev) => [track.id, ...prev]);
    }

    setDuration(track.durationSec || 180);
    setCurrentTime(0);
    recordHistory(track.id);

    audioEngine.ensureGraph();
    audioEngine.applyEqualizer(eqConfig);
    if (playbackSettings.crossfadeSec > 0) {
      audioEngine.rampGain(
        0.04,
        volume,
        Math.min(3, playbackSettings.crossfadeSec * 0.5)
      );
    } else {
      audioEngine.setVolume(volume);
    }

    if (track.sourceType === 'file' && track.fileUrl && audioElRef.current) {
      audioEngine.stopSynth();
      audioEngine.attachAudioElement(audioElRef.current);
      audioElRef.current.src = track.fileUrl;
      void audioElRef.current.play();
    } else {
      audioElRef.current?.pause();
      audioEngine.startSynth(track.synthSeed ?? 0);
    }
    setIsPlaying(true);
  };

  const startVideo = (video: VideoMediaItem) => {
    audioElRef.current?.pause();
    audioEngine.stopSynth();
    setActiveVideo(video);
    setVideoMinimized(false);
    setDuration(video.durationSec || 120);
    setCurrentTime(0);
    audioEngine.ensureGraph();
    audioEngine.applyEqualizer(eqConfig);
    audioEngine.setVolume(volume);

    if (video.sourceType === 'file' && video.fileUrl && videoElRef.current) {
      audioEngine.attachVideoElement(videoElRef.current);
      videoElRef.current.src = video.fileUrl;
      void videoElRef.current.play();
    } else {
      audioEngine.startSynth(2);
    }
    setIsPlaying(true);
  };

  const togglePlayPause = () => {
    if (activeVideo) {
      if (isPlaying) {
        pausePlayback();
      } else {
        audioEngine.ensureGraph();
        if (activeVideo.sourceType === 'file' && videoElRef.current) {
          void videoElRef.current.play();
        } else {
          audioEngine.startSynth(2);
        }
        setIsPlaying(true);
      }
      return;
    }

    if (!currentTrack) return;
    if (isPlaying) {
      pausePlayback();
    } else {
      audioEngine.ensureGraph();
      audioEngine.applyEqualizer(eqConfig);
      if (currentTrack.sourceType === 'file' && currentTrack.fileUrl && audioElRef.current) {
        if (!audioElRef.current.src) {
          audioEngine.attachAudioElement(audioElRef.current);
          audioElRef.current.src = currentTrack.fileUrl;
        }
        void audioElRef.current.play();
      } else {
        audioEngine.startSynth(currentTrack.synthSeed ?? 0);
      }
      setIsPlaying(true);
    }
  };

  const handleTrackEnded = () => {
    if (activeVideo) {
      if (repeat === 'one') {
        setCurrentTime(0);
        if (videoElRef.current) {
          videoElRef.current.currentTime = 0;
          void videoElRef.current.play();
        }
      } else {
        pausePlayback();
      }
      return;
    }

    if (repeat === 'one' && currentTrack) {
      startTrack(currentTrack);
      return;
    }

    const idx = queueIds.indexOf(currentTrackId);
    if (shuffle && queueIds.length > 1) {
      const candidates = queueIds.filter((id) => id !== currentTrackId);
      const nextId = candidates[Math.floor(Math.random() * candidates.length)];
      const nextTrack = tracks.find((t) => t.id === nextId);
      if (nextTrack) startTrack(nextTrack);
      return;
    }

    if (idx >= 0 && idx < queueIds.length - 1) {
      const nextTrack = tracks.find((t) => t.id === queueIds[idx + 1]);
      if (nextTrack) startTrack(nextTrack);
    } else if (repeat === 'all' && queueIds.length > 0) {
      const firstTrack = tracks.find((t) => t.id === queueIds[0]);
      if (firstTrack) startTrack(firstTrack);
    } else {
      pausePlayback();
    }
  };

  const playNext = () => {
    if (queueIds.length === 0) return;
    setTrackSlideDir('next');
    triggerHaptic(12);
    if (shuffle && queueIds.length > 1) {
      const candidates = queueIds.filter((id) => id !== currentTrackId);
      const nextId = candidates[Math.floor(Math.random() * candidates.length)];
      const t = tracks.find((item) => item.id === nextId);
      if (t) startTrack(t);
      return;
    }
    const idx = queueIds.indexOf(currentTrackId);
    const nextIdx = (idx + 1) % queueIds.length;
    const nextTrack = tracks.find((t) => t.id === queueIds[nextIdx]);
    if (nextTrack) startTrack(nextTrack);
  };

  const playPrev = () => {
    setTrackSlideDir('prev');
    triggerHaptic(12);
    if (currentTime > 3) {
      seekTo(0);
      return;
    }
    if (queueIds.length === 0) return;
    const idx = queueIds.indexOf(currentTrackId);
    const prevIdx = idx <= 0 ? queueIds.length - 1 : idx - 1;
    const prevTrack = tracks.find((t) => t.id === queueIds[prevIdx]);
    if (prevTrack) startTrack(prevTrack);
  };

  const seekTo = (sec: number) => {
    const clamped = Math.max(0, Math.min(duration, sec));
    setCurrentTime(clamped);
    if (activeVideo?.sourceType === 'file' && videoElRef.current) {
      videoElRef.current.currentTime = clamped;
    } else if (currentTrack?.sourceType === 'file' && audioElRef.current) {
      audioElRef.current.currentTime = clamped;
    }
  };

  const runAutoLibraryScan = (audioOk = audioPermGranted, videoOk = videoPermGranted) => {
    if (!audioOk && !videoOk) {
      setPermissionPromptOpen(true);
      return;
    }
    setIsScanningLibrary(true);
    window.setTimeout(() => {
      setIsScanningLibrary(false);
      const parts: string[] = [];
      if (audioOk) parts.push(`${tracks.length} canciones`);
      if (videoOk) parts.push(`${videos.length} vídeos`);
      showNotice(`Biblioteca actualizada automáticamente (${parts.join(' · ')}).`);
    }, 550);
  };

  const grantAllMediaPermissions = () => {
    setMediaPermissionPrompted(true);
    setAudioPermGranted(true);
    setVideoPermGranted(true);
    setPermissionPromptOpen(false);
    runAutoLibraryScan(true, true);
  };

  const denyMediaPermissions = () => {
    setMediaPermissionPrompted(true);
    setAudioPermGranted(false);
    setVideoPermGranted(false);
    setPermissionPromptOpen(false);
  };

  const handlePickBackground = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    try {
      const dataUrl = await compressImageFileToDataUrl(file);
      setAppearance((prev) => ({ ...prev, customBgDataUrl: dataUrl }));
      showNotice('Fondo personalizado aplicado y guardado.');
    } catch {
      showNotice('No se pudo cargar la imagen seleccionada.');
    }
  };

  const handlePickTrackCover = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    const targetId = coverTargetTrackIdRef.current;
    coverTargetTrackIdRef.current = null;
    e.target.value = '';
    if (!file || !targetId) return;
    try {
      const dataUrl = await compressImageFileToDataUrl(file, 900);
      setTracks((prev) =>
        prev.map((t) => (t.id === targetId ? { ...t, coverUrl: dataUrl } : t))
      );
      showNotice('Portada personalizada actualizada.');
    } catch {
      showNotice('No se pudo actualizar la portada.');
    }
  };

  const handleExportPlaylist = (pl: PlaylistItem) => {
    const resolvedTracks = pl.trackIds
      .map((id) => tracks.find((t) => t.id === id))
      .filter((t): t is TrackItem => Boolean(t))
      .map((t) => ({
        title: t.title,
        artist: t.artist,
        album: t.album,
        filePath: t.filePathLabel || t.title,
      }));
    const payload = JSON.stringify({ name: pl.name, app: 'Luma Player', tracks: resolvedTracks }, null, 2);
    const blob = new Blob([payload], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `${pl.name.replace(/[^a-z0-9-_]/gi, '_')}.json`;
    a.click();
    URL.revokeObjectURL(url);
    showNotice(`Playlist "${pl.name}" exportada.`);
  };

  const handleImportPlaylistFile = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    const raw = await file.text();
    const trimmed = raw.trim();
    const fallbackName = file.name.replace(/\.[^/.]+$/, '') || 'Playlist importada';
    let name = fallbackName;
    const matchedIds: string[] = [];

    if (trimmed.startsWith('{')) {
      try {
        const parsed = JSON.parse(trimmed) as {
          name?: string;
          tracks?: Array<{ title?: string; artist?: string; filePath?: string }>;
        };
        if (parsed.name) name = parsed.name;
        for (const item of parsed.tracks ?? []) {
          const match = tracks.find(
            (t) =>
              (item.filePath && t.filePathLabel?.toLowerCase() === item.filePath.toLowerCase()) ||
              (item.title &&
                t.title.toLowerCase() === item.title.toLowerCase() &&
                (!item.artist || t.artist.toLowerCase() === item.artist.toLowerCase()))
          );
          if (match && !matchedIds.includes(match.id)) matchedIds.push(match.id);
        }
      } catch {
        showNotice('Archivo JSON de playlist no válido.');
        return;
      }
    } else {
      for (const line of trimmed.split(/\r?\n/)) {
        const clean = line.trim();
        if (!clean || clean.startsWith('#')) continue;
        const base = clean.split(/[/\\]/).pop()?.replace(/\.[^/.]+$/, '') ?? clean;
        const match = tracks.find(
          (t) =>
            t.title.toLowerCase() === base.toLowerCase() ||
            t.filePathLabel?.toLowerCase() === clean.toLowerCase()
        );
        if (match && !matchedIds.includes(match.id)) matchedIds.push(match.id);
      }
    }

    setPlaylists((prev) => [
      {
        id: `pl-${Date.now()}`,
        name,
        accentGradient: 'from-sky-400 to-indigo-500',
        trackIds: matchedIds,
      },
      ...prev,
    ]);
    showNotice(`Playlist "${name}" importada (${matchedIds.length} pista(s) vinculadas).`);
  };

  const toggleFavorite = (id: string) => {
    setFavoriteIds((prev) =>
      prev.includes(id) ? prev.filter((x) => x !== id) : [id, ...prev]
    );
  };

  const enqueueNext = (trackId: string) => {
    setQueueIds((prev) => {
      const clean = prev.filter((id) => id !== trackId);
      const curIdx = clean.indexOf(currentTrackId);
      if (curIdx === -1) return [trackId, ...clean];
      const next = [...clean];
      next.splice(curIdx + 1, 0, trackId);
      return next;
    });
    showNotice('Añadida para sonar a continuación.');
  };

  const enqueueEnd = (trackId: string) => {
    setQueueIds((prev) => (prev.includes(trackId) ? prev : [...prev, trackId]));
    showNotice('Añadida al final de la cola.');
  };

  const filteredTracks = useMemo(() => {
    const base = tracks
      .filter((t) => !onlyFavorites || favoriteIds.includes(t.id))
      .filter((t) => {
        if (durationFilter === 'short') return t.durationSec < 120;
        if (durationFilter === 'medium') return t.durationSec >= 120 && t.durationSec <= 300;
        if (durationFilter === 'long') return t.durationSec > 300;
        return true;
      })
      .filter((t) => {
        if (!searchQuery.trim()) return true;
        const q = searchQuery.toLowerCase();
        return (
          t.title.toLowerCase().includes(q) ||
          t.artist.toLowerCase().includes(q) ||
          t.album.toLowerCase().includes(q)
        );
      })
      .sort((a, b) => {
        if (sortBy === 'title') return a.title.localeCompare(b.title);
        if (sortBy === 'artist') return a.artist.localeCompare(b.artist);
        if (sortBy === 'album') return a.album.localeCompare(b.album);
        if (sortBy === 'duration') return a.durationSec - b.durationSec;
        return a.addedAt - b.addedAt;
      });
    return sortAsc ? base : [...base].reverse();
  }, [tracks, onlyFavorites, favoriteIds, durationFilter, searchQuery, sortBy, sortAsc]);

  const albums = useMemo(() => {
    const map = new Map<string, { name: string; artist: string; cover: string; items: TrackItem[] }>();
    tracks.forEach((t) => {
      const existing = map.get(t.album);
      if (existing) existing.items.push(t);
      else map.set(t.album, { name: t.album, artist: t.artist, cover: t.coverUrl, items: [t] });
    });
    return Array.from(map.values()).filter(
      (a) =>
        !searchQuery.trim() ||
        a.name.toLowerCase().includes(searchQuery.toLowerCase()) ||
        a.artist.toLowerCase().includes(searchQuery.toLowerCase())
    );
  }, [tracks, searchQuery]);

  const artists = useMemo(() => {
    const map = new Map<string, { name: string; cover: string; items: TrackItem[] }>();
    tracks.forEach((t) => {
      const existing = map.get(t.artist);
      if (existing) existing.items.push(t);
      else map.set(t.artist, { name: t.artist, cover: t.coverUrl, items: [t] });
    });
    return Array.from(map.values()).filter(
      (a) => !searchQuery.trim() || a.name.toLowerCase().includes(searchQuery.toLowerCase())
    );
  }, [tracks, searchQuery]);

  const duplicateGroups = useMemo(() => {
    const map = new Map<string, TrackItem[]>();
    tracks.forEach((t) => {
      const sig = `${t.title.trim().toLowerCase()}|${t.artist.trim().toLowerCase()}|${Math.round(t.durationSec)}`;
      const list = map.get(sig) ?? [];
      list.push(t);
      map.set(sig, list);
    });
    return Array.from(map.values()).filter((list) => list.length > 1);
  }, [tracks]);

  const queueTracks = useMemo(
    () =>
      queueIds
        .map((id) => tracks.find((t) => t.id === id))
        .filter((t): t is TrackItem => Boolean(t)),
    [queueIds, tracks]
  );

  const recentTracks = useMemo(
    () =>
      historyIds
        .map((id) => tracks.find((t) => t.id === id))
        .filter((t): t is TrackItem => Boolean(t)),
    [historyIds, tracks]
  );

  const moveQueueItem = (from: number, to: number) => {
    if (to < 0 || to >= queueIds.length) return;
    setQueueIds((prev) => {
      const next = [...prev];
      const [moved] = next.splice(from, 1);
      next.splice(to, 0, moved);
      return next;
    });
  };

  const selectedPlaylist = playlists.find((p) => p.id === selectedPlaylistId) ?? null;
  const isCurrentFavorite = currentTrack ? favoriteIds.includes(currentTrack.id) : false;

  const glassCardStyle: React.CSSProperties = useMemo(
    () => ({
      backgroundColor: isDarkEffective
        ? `rgba(11, 23, 52, ${(appearance.cardOpacity * 0.78).toFixed(2)})`
        : `rgba(255, 255, 255, ${Math.min(0.94, Math.max(0.45, appearance.cardOpacity)).toFixed(2)})`,
    }),
    [isDarkEffective, appearance.cardOpacity]
  );

  const navItems: { id: NavSection; label: string; icon: React.ComponentType<{ className?: string }> }[] = [
    { id: 'home', label: 'Inicio', icon: Home },
    { id: 'music', label: 'Música', icon: Music2 },
    { id: 'videos', label: 'Vídeos', icon: Video },
    { id: 'playlists', label: 'Playlists', icon: ListMusic },
    { id: 'settings', label: 'Ajustes', icon: Settings },
  ];

  const desktopNavItems: { id: NavSection; label: string }[] = [
    { id: 'home', label: 'Inicio' },
    { id: 'music', label: 'Música' },
    { id: 'videos', label: 'Vídeos' },
    { id: 'playlists', label: 'Playlists' },
    { id: 'queue', label: 'Cola' },
    { id: 'equalizer', label: 'Ecualizador' },
    { id: 'settings', label: 'Ajustes' },
  ];

  const swipeThreshold =
    appearance.gestureSensitivity === 'low'
      ? 120
      : appearance.gestureSensitivity === 'high'
      ? 44
      : 75;

  const handleArtworkSwipeStart = (e: React.PointerEvent<HTMLDivElement>) => {
    pointerStartXRef.current = e.clientX;
    pointerDraggedRef.current = false;
    e.currentTarget.setPointerCapture?.(e.pointerId);
  };

  const handleArtworkSwipeMove = (e: React.PointerEvent<HTMLDivElement>) => {
    if (pointerStartXRef.current === null) return;
    const dx = e.clientX - pointerStartXRef.current;
    if (Math.abs(dx) > 8) pointerDraggedRef.current = true;
    const clamped = Math.max(-135, Math.min(135, dx));
    setSwipeDragX(clamped);
  };

  const handleArtworkSwipeEnd = (e: React.PointerEvent<HTMLDivElement>) => {
    if (pointerStartXRef.current === null) return;
    const dx = e.clientX - pointerStartXRef.current;
    pointerStartXRef.current = null;
    setSwipeDragX(0);
    if (dx < -swipeThreshold) {
      playNext();
    } else if (dx > swipeThreshold) {
      playPrev();
    } else if (!pointerDraggedRef.current && Math.abs(dx) < 8) {
      triggerHaptic(8);
      setCoverModalOpen(true);
    }
  };

  const displayTime = seekingTime ?? currentTime;
  const visualizerLabels: Record<VisualizerMode, string> = {
    spectrum: 'Espectro',
    bars: 'Barras',
    waveform: 'Ondas',
    circular: 'Circular',
    animated_waves: 'Ondas animadas',
  };

  return (
    <div className="min-h-screen w-full relative overflow-x-hidden bg-gradient-to-b from-slate-100 via-sky-50 to-indigo-100 dark:from-[#040A18] dark:via-[#081530] dark:to-[#030712] text-slate-900 dark:text-slate-100 transition-colors duration-300">
      {/* Fondo personalizado persistente con desenfoque, brillo y oscurecimiento */}
      {appearance.customBgDataUrl && (
        <div aria-hidden="true" className="pointer-events-none fixed inset-0 z-0 overflow-hidden">
          <img
            src={appearance.customBgDataUrl}
            alt=""
            className="w-full h-full object-cover scale-105"
            style={{
              filter: `blur(${appearance.batterySaver ? 0 : Math.round(appearance.bgBlur * 28)}px) brightness(${appearance.bgBrightness})`,
            }}
          />
          <div
            className="absolute inset-0"
            style={{
              backgroundColor: isDarkEffective
                ? `rgba(4, 10, 24, ${appearance.bgDim})`
                : `rgba(241, 246, 255, ${Math.min(0.76, appearance.bgDim * 0.72)})`,
            }}
          />
        </div>
      )}

      {/* Orbes ambientales Liquid Glass (reaccionan lentamente al color de la portada activa) */}
      {effectiveDynamicBg && (
        <div aria-hidden="true" className="pointer-events-none fixed inset-0 z-0 overflow-hidden">
          <div
            className="absolute -top-32 -left-24 w-[440px] h-[440px] rounded-full blur-[120px] opacity-35 dark:opacity-45 transition-colors duration-1000"
            style={{ background: ambientColors?.primary ?? accent.primary }}
          />
          <div
            className="absolute bottom-[-120px] right-[-80px] w-[480px] h-[480px] rounded-full blur-[130px] opacity-25 dark:opacity-35 transition-colors duration-1000"
            style={{ background: ambientColors?.secondary ?? '#6A4CFF' }}
          />
        </div>
      )}

      {/* Audio oculto para reproducción real de archivos locales */}
      <audio
        ref={audioElRef}
        onTimeUpdate={(e) => setCurrentTime(e.currentTarget.currentTime)}
        onLoadedMetadata={(e) => {
          const d = e.currentTarget.duration;
          if (Number.isFinite(d) && d > 0) setDuration(d);
        }}
        onEnded={handleTrackEnded}
      />

      {/* Selectores ocultos de personalización y playlists */}
      <input
        ref={bgPickerRef}
        type="file"
        accept="image/*"
        onChange={handlePickBackground}
        className="hidden"
      />
      <input
        ref={trackCoverPickerRef}
        type="file"
        accept="image/*"
        onChange={handlePickTrackCover}
        className="hidden"
      />
      <input
        ref={playlistImportRef}
        type="file"
        accept=".json,.m3u,.m3u8,application/json,text/plain"
        onChange={handleImportPlaylistFile}
        className="hidden"
      />

      {/* Aviso rápido de estado */}
      {statusNotice && (
        <div className="fixed top-20 right-4 z-50 luma-glass px-4 py-2.5 rounded-2xl bg-slate-900/90 dark:bg-white/15 text-white text-xs font-medium border border-white/20 shadow-xl">
          {statusNotice}
        </div>
      )}

      {/* Barra superior única y unificada */}
      <header className="sticky top-0 z-30 luma-glass-dock bg-white/75 dark:bg-[#08132B]/75 border-b border-slate-200/70 dark:border-white/10">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 h-16 flex items-center justify-between gap-6">
          <button
            onClick={() => {
              triggerHaptic(8);
              setSection('home');
            }}
            className="flex items-center gap-2.5 text-lg font-bold tracking-tight text-slate-900 dark:text-white whitespace-nowrap shrink-0 cursor-pointer"
          >
            <svg viewBox="0 0 32 32" className="w-7 h-7 shrink-0" aria-hidden="true">
              <defs>
                <linearGradient id="luma-mark-grad" x1="0%" y1="0%" x2="100%" y2="100%">
                  <stop offset="0%" stopColor={accent.secondary} />
                  <stop offset="55%" stopColor={accent.primary} />
                  <stop offset="100%" stopColor="#8C6BFF" />
                </linearGradient>
              </defs>
              <path
                d="M9 6.5C9 5.3 10.3 4.6 11.3 5.2L25.5 14.7C26.4 15.3 26.4 16.7 25.5 17.3L11.3 26.8C10.3 27.4 9 26.7 9 25.5Z"
                fill="url(#luma-mark-grad)"
                stroke="rgba(255,255,255,0.65)"
                strokeWidth="1.4"
              />
            </svg>
            <span className="font-display">Luma Player</span>
          </button>

          <nav className="hidden lg:flex items-center gap-1 p-1 rounded-2xl bg-slate-900/5 dark:bg-white/[0.05] border border-slate-200/60 dark:border-white/10 text-xs font-medium">
            {desktopNavItems.map((item) => {
              const active = section === item.id;
              return (
                <button
                  key={item.id}
                  onClick={() => {
                    triggerHaptic(8);
                    if (item.id === 'playlists') setSelectedPlaylistId(null);
                    setSection(item.id);
                  }}
                  className={`px-3.5 py-1.5 rounded-xl whitespace-nowrap shrink-0 transition-all duration-200 cursor-pointer ${
                    active
                      ? 'text-white font-semibold shadow-sm'
                      : 'text-slate-600 dark:text-slate-300 hover:text-slate-950 dark:hover:text-white'
                  }`}
                  style={
                    active
                      ? {
                          background: `linear-gradient(135deg, ${accent.primary}, ${accent.secondary})`,
                        }
                      : undefined
                  }
                >
                  {item.label}
                </button>
              );
            })}
          </nav>

          <div className="flex items-center gap-2.5 shrink-0">
            {sleepRemainingSec > 0 && (
              <button
                onClick={() => setSleepDialogOpen(true)}
                className="hidden sm:inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-sky-500/15 text-xs font-medium tabular-nums text-sky-600 dark:text-sky-300 cursor-pointer"
              >
                <Clock className="w-3.5 h-3.5" />
                <span>{formatTime(sleepRemainingSec)}</span>
              </button>
            )}
          </div>
        </div>
      </header>

      {/* Contenido principal */}
      <main className="relative z-10 max-w-7xl mx-auto px-4 sm:px-6 pt-6 pb-36 lg:pb-12">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
          {/* Columna de trabajo */}
          <section key={section} className="lg:col-span-7 xl:col-span-8 space-y-6 luma-section-in">
            {sleepRemainingSec > 0 && (
              <div className="sm:hidden flex justify-end">
                <button
                  onClick={() => setSleepDialogOpen(true)}
                  className="text-xs font-medium tabular-nums text-sky-600 dark:text-sky-300 flex items-center gap-1.5 cursor-pointer"
                >
                  <Clock className="w-3.5 h-3.5" />
                  <span>Apagado en {formatTime(sleepRemainingSec)}</span>
                </button>
              </div>
            )}

            {/* Visor de vídeo activo */}
            {activeVideo && !videoMinimized && (
              <div
                ref={videoContainerRef}
                className="relative rounded-3xl overflow-hidden bg-black border border-white/15 shadow-2xl"
              >
                {activeVideo.sourceType === 'file' && activeVideo.fileUrl ? (
                  <video
                    ref={videoElRef}
                    className="w-full aspect-video object-contain bg-black"
                    playsInline
                    onTimeUpdate={(e) => setCurrentTime(e.currentTarget.currentTime)}
                    onLoadedMetadata={(e) => {
                      const d = e.currentTarget.duration;
                      if (Number.isFinite(d) && d > 0) setDuration(d);
                    }}
                    onEnded={handleTrackEnded}
                  />
                ) : (
                  <div className="relative w-full aspect-video overflow-hidden">
                    <img
                      src={activeVideo.posterUrl}
                      alt={activeVideo.title}
                      referrerPolicy="no-referrer"
                      className={`w-full h-full object-cover transition-transform duration-1000 ${
                        isPlaying ? 'scale-105' : 'scale-100'
                      }`}
                    />
                    <div className="absolute inset-0 bg-gradient-to-t from-black/85 via-black/25 to-black/50" />
                  </div>
                )}

                <div className="absolute top-0 inset-x-0 p-4 flex items-center justify-between gap-4 bg-gradient-to-b from-black/70 to-transparent">
                  <div className="min-w-0">
                    <p className="text-sm font-semibold text-white truncate">{activeVideo.title}</p>
                    <p className="text-xs text-slate-300">
                      {activeVideo.folder} · {activeVideo.resolution}
                    </p>
                  </div>
                  <div className="flex items-center gap-2">
                    <button
                      onClick={() => setVideoMinimized(true)}
                      className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-white/15 hover:bg-white/25 text-white text-xs font-medium backdrop-blur-md cursor-pointer"
                    >
                      <Headphones className="w-3.5 h-3.5" />
                      <span>Solo audio</span>
                    </button>
                    <button
                      onClick={() => {
                        if (document.fullscreenElement) {
                          void document.exitFullscreen();
                        } else {
                          void videoContainerRef.current?.requestFullscreen();
                        }
                      }}
                      aria-label="Pantalla completa"
                      className="p-2 rounded-xl bg-white/15 hover:bg-white/25 text-white backdrop-blur-md cursor-pointer"
                    >
                      <Maximize2 className="w-4 h-4" />
                    </button>
                  </div>
                </div>

                <div className="absolute bottom-0 inset-x-0 p-4 bg-gradient-to-t from-black/85 via-black/50 to-transparent space-y-2">
                  <div className="flex items-center justify-between text-xs text-slate-200 tabular-nums">
                    <span>{formatTime(currentTime)}</span>
                    <span>{formatTime(duration)}</span>
                  </div>
                  <input
                    type="range"
                    min={0}
                    max={duration || 1}
                    step={0.5}
                    value={currentTime}
                    onChange={(e) => seekTo(Number(e.target.value))}
                    className="luma-slider w-full"
                    style={{
                      background: `linear-gradient(to right, ${accent.secondary} ${(currentTime / (duration || 1)) * 100}%, rgba(255,255,255,0.25) 0%)`,
                    }}
                  />
                  <div className="flex items-center justify-center gap-6 pt-1">
                    <button
                      onClick={() => seekTo(currentTime - 10)}
                      className="p-2 text-white/90 hover:text-white cursor-pointer"
                      aria-label="Retroceder 10 segundos"
                    >
                      <RotateCcw className="w-5 h-5" />
                    </button>
                    <button
                      onClick={togglePlayPause}
                      className="w-11 h-11 rounded-full flex items-center justify-center text-white shadow-lg cursor-pointer"
                      style={{ backgroundColor: accent.primary }}
                      aria-label={isPlaying ? 'Pausar' : 'Reproducir'}
                    >
                      {isPlaying ? <Pause className="w-5 h-5" /> : <Play className="w-5 h-5 ml-0.5" />}
                    </button>
                    <button
                      onClick={() => seekTo(currentTime + 10)}
                      className="p-2 text-white/90 hover:text-white cursor-pointer"
                      aria-label="Avanzar 10 segundos"
                    >
                      <RotateCw className="w-5 h-5" />
                    </button>
                  </div>
                </div>
              </div>
            )}

            {/* SECCIÓN: INICIO */}
            {section === 'home' && !audioPermGranted && !videoPermGranted && mediaPermissionPrompted && (
              <div
                style={glassCardStyle}
                className="luma-glass rounded-3xl p-8 border border-slate-200/80 dark:border-white/15 text-center space-y-5"
              >
                <div
                  className="w-16 h-16 mx-auto rounded-full flex items-center justify-center border border-white/25"
                  style={{ background: `linear-gradient(135deg, ${accent.primary}33, ${accent.secondary}33)` }}
                >
                  <FolderOpen className="w-7 h-7" style={{ color: accent.secondary }} />
                </div>
                <div className="space-y-2 max-w-md mx-auto">
                  <h2 className="font-display text-xl font-bold text-slate-900 dark:text-white">
                    Acceso necesario a tu biblioteca
                  </h2>
                  <p className="text-sm text-slate-600 dark:text-slate-300 leading-relaxed">
                    Concede acceso local para detectar automáticamente tu música (MP3, FLAC, AAC, WAV) y tus vídeos (MP4, MKV, WebM) mediante MediaStore, sin servidores ni conexión a Internet.
                  </p>
                </div>
                <div className="flex flex-col sm:flex-row items-center justify-center gap-3 pt-1">
                  <button
                    onClick={() => {
                      triggerHaptic(12);
                      setPermissionPromptOpen(true);
                    }}
                    className="w-full sm:w-auto inline-flex items-center justify-center gap-2 px-5 py-3 rounded-2xl text-sm font-semibold text-white shadow-lg cursor-pointer"
                    style={{ background: `linear-gradient(135deg, ${accent.primary}, ${accent.secondary})` }}
                  >
                    <LockOpen className="w-4 h-4" />
                    <span>Solicitar permisos</span>
                  </button>
                  <button
                    onClick={() => {
                      triggerHaptic(8);
                      setAppPermissionsDialogOpen(true);
                    }}
                    className="w-full sm:w-auto inline-flex items-center justify-center gap-2 px-5 py-3 rounded-2xl text-sm font-semibold bg-white/70 dark:bg-white/[0.08] border border-slate-200 dark:border-white/15 text-slate-800 dark:text-white cursor-pointer"
                  >
                    <Settings className="w-4 h-4" />
                    <span>Abrir ajustes de la aplicación</span>
                  </button>
                </div>
              </div>
            )}

            {section === 'home' && (audioPermGranted || videoPermGranted || !mediaPermissionPrompted) && (
              <div className="space-y-6">
                {/* Accesos rápidos sin duplicar navegación */}
                <div className="flex items-center gap-2.5 overflow-x-auto luma-carousel pb-0.5">
                  <button
                    onClick={() => {
                      triggerHaptic(8);
                      setSection('queue');
                    }}
                    style={glassCardStyle}
                    className="luma-glass-row inline-flex items-center gap-2 px-3.5 py-2 rounded-2xl border border-slate-200/80 dark:border-white/15 text-xs font-semibold text-slate-800 dark:text-slate-100 whitespace-nowrap shrink-0 cursor-pointer active:scale-[0.97] transition-transform"
                  >
                    <ListMusic className="w-3.5 h-3.5" style={{ color: accent.primary }} />
                    <span>Cola ({queueTracks.length})</span>
                  </button>
                  <button
                    onClick={() => {
                      triggerHaptic(8);
                      setSection('equalizer');
                    }}
                    style={glassCardStyle}
                    className="luma-glass-row inline-flex items-center gap-2 px-3.5 py-2 rounded-2xl border border-slate-200/80 dark:border-white/15 text-xs font-semibold text-slate-800 dark:text-slate-100 whitespace-nowrap shrink-0 cursor-pointer active:scale-[0.97] transition-transform"
                  >
                    <SlidersHorizontal className="w-3.5 h-3.5" style={{ color: accent.primary }} />
                    <span>Ecualizador</span>
                  </button>
                  <button
                    onClick={() => {
                      triggerHaptic(8);
                      setOnlyFavorites(true);
                      setSection('music');
                    }}
                    style={glassCardStyle}
                    className="luma-glass-row inline-flex items-center gap-2 px-3.5 py-2 rounded-2xl border border-slate-200/80 dark:border-white/15 text-xs font-semibold text-slate-800 dark:text-slate-100 whitespace-nowrap shrink-0 cursor-pointer active:scale-[0.97] transition-transform"
                  >
                    <Heart className="w-3.5 h-3.5 text-pink-500" />
                    <span>Favoritos ({favoriteIds.length})</span>
                  </button>
                </div>

                {/* Tarjeta principal de reproducción actual */}
                <div
                  style={glassCardStyle}
                  className="luma-glass rounded-3xl p-5 border border-slate-200/80 dark:border-white/15"
                >
                  <div className="flex flex-col sm:flex-row sm:items-center gap-5">
                    <img
                      src={activeCover}
                      alt={activeTitle}
                      referrerPolicy="no-referrer"
                      className="w-24 h-24 sm:w-28 sm:h-28 rounded-2xl object-cover shadow-lg shrink-0 transition-transform duration-500"
                    />
                    <div className="flex-1 min-w-0">
                      <p className="text-xs font-semibold mb-1" style={{ color: accent.primary }}>
                        Reproducción actual
                      </p>
                      <h1 className="font-display text-2xl sm:text-3xl font-bold text-slate-900 dark:text-white truncate">
                        {activeTitle}
                      </h1>
                      <p className="text-sm text-slate-600 dark:text-slate-300 mt-1 truncate">
                        {activeSubtitle} · {tracks.length} canciones · {videos.length} vídeos
                      </p>
                    </div>
                    <div className="flex items-center gap-2 shrink-0">
                      <button
                        onClick={() => {
                          triggerHaptic(14);
                          togglePlayPause();
                        }}
                        className="w-12 h-12 rounded-2xl flex items-center justify-center text-white shadow-lg transition-transform active:scale-95 cursor-pointer"
                        style={{
                          background: `linear-gradient(135deg, ${accent.primary}, ${accent.secondary})`,
                        }}
                        aria-label={isPlaying ? 'Pausar' : 'Reproducir'}
                      >
                        {isPlaying ? <Pause className="w-5 h-5" /> : <Play className="w-5 h-5 ml-0.5" />}
                      </button>
                    </div>
                  </div>
                </div>

                {/* Carrusel horizontal de Recientes */}
                <div className="space-y-3">
                  <div className="flex items-center justify-between">
                    <h2 className="font-display text-lg font-bold text-slate-900 dark:text-white">
                      Recientes
                    </h2>
                    <button
                      onClick={() => setSection('music')}
                      className="inline-flex items-center gap-1 text-xs font-medium text-slate-600 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white cursor-pointer"
                    >
                      <span>Ver todo</span>
                      <ChevronRight className="w-4 h-4" />
                    </button>
                  </div>
                  <div className="flex gap-4 overflow-x-auto luma-carousel pb-1 snap-x">
                    {(recentTracks.length > 0 ? recentTracks : tracks).slice(0, 8).map((track) => (
                      <button
                        key={track.id}
                        onClick={() => startTrack(track)}
                        style={glassCardStyle}
                        className="group text-left luma-glass rounded-2xl p-2.5 w-36 sm:w-40 shrink-0 snap-start border border-slate-200/80 dark:border-white/12 hover:border-sky-400/50 transition-all cursor-pointer"
                      >
                        <div className="relative overflow-hidden rounded-xl aspect-square mb-2.5">
                          <img
                            src={track.coverUrl}
                            alt={track.title}
                            referrerPolicy="no-referrer"
                            className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-300"
                          />
                        </div>
                        <p className="text-sm font-semibold text-slate-900 dark:text-white truncate">
                          {track.title}
                        </p>
                        <p className="text-xs text-slate-500 dark:text-slate-400 truncate">
                          {track.artist}
                        </p>
                      </button>
                    ))}
                  </div>
                </div>

                {/* Carrusel horizontal de Vídeos recientes */}
                {videos.length > 0 && (
                  <div className="space-y-3">
                    <div className="flex items-center justify-between">
                      <h2 className="font-display text-lg font-bold text-slate-900 dark:text-white">
                        Vídeos recientes
                      </h2>
                      <button
                        onClick={() => setSection('videos')}
                        className="inline-flex items-center gap-1 text-xs font-medium text-slate-600 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white cursor-pointer"
                      >
                        <span>Ver todo</span>
                        <ChevronRight className="w-4 h-4" />
                      </button>
                    </div>
                    <div className="flex gap-4 overflow-x-auto luma-carousel pb-1 snap-x">
                      {videos.slice(0, 6).map((vid) => (
                        <button
                          key={vid.id}
                          onClick={() => startVideo(vid)}
                          style={glassCardStyle}
                          className="group text-left luma-glass rounded-2xl overflow-hidden w-60 shrink-0 snap-start border border-slate-200/80 dark:border-white/12 hover:border-sky-400/50 transition-all cursor-pointer"
                        >
                          <div className="relative aspect-video overflow-hidden">
                            <img
                              src={vid.posterUrl}
                              alt={vid.title}
                              referrerPolicy="no-referrer"
                              className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-300"
                            />
                            <span className="absolute bottom-2 right-2 px-1.5 py-0.5 rounded-md bg-black/70 text-[10px] font-semibold text-white tabular-nums">
                              {formatTime(vid.durationSec)}
                            </span>
                          </div>
                          <div className="p-3">
                            <p className="text-sm font-semibold text-slate-900 dark:text-white truncate">
                              {vid.title}
                            </p>
                            <p className="text-xs text-slate-500 dark:text-slate-400 truncate">
                              {vid.folder}
                            </p>
                          </div>
                        </button>
                      ))}
                    </div>
                  </div>
                )}

                {/* Tus playlists */}
                <div className="space-y-3">
                  <div className="flex items-center justify-between">
                    <h2 className="font-display text-lg font-bold text-slate-900 dark:text-white">
                      Tus playlists
                    </h2>
                    <button
                      onClick={() => {
                        setSelectedPlaylistId(null);
                        setSection('playlists');
                      }}
                      className="inline-flex items-center gap-1 text-xs font-medium text-slate-600 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white cursor-pointer"
                    >
                      <span>Ver todo</span>
                      <ChevronRight className="w-4 h-4" />
                    </button>
                  </div>
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                    <button
                      onClick={() => {
                        setOnlyFavorites(true);
                        setSection('music');
                      }}
                      style={glassCardStyle}
                      className="flex items-center gap-3.5 p-3.5 rounded-2xl luma-glass border border-slate-200/80 dark:border-white/12 hover:border-sky-400/50 transition-colors text-left cursor-pointer"
                    >
                      <div className="w-12 h-12 rounded-xl bg-gradient-to-br from-violet-500 to-pink-500 flex items-center justify-center text-white shrink-0">
                        <Heart className="w-5 h-5 fill-current" />
                      </div>
                      <div className="flex-1 min-w-0">
                        <p className="text-sm font-semibold text-slate-900 dark:text-white">Favoritos</p>
                        <p className="text-xs text-slate-500 dark:text-slate-400 tabular-nums">
                          {favoriteIds.length} canciones
                        </p>
                      </div>
                      <ChevronRight className="w-4 h-4 text-slate-400" />
                    </button>

                    {playlists.slice(0, 3).map((pl) => (
                      <button
                        key={pl.id}
                        onClick={() => {
                          setSelectedPlaylistId(pl.id);
                          setSection('playlists');
                        }}
                        style={glassCardStyle}
                        className="flex items-center gap-3.5 p-3.5 rounded-2xl luma-glass border border-slate-200/80 dark:border-white/12 hover:border-sky-400/50 transition-colors text-left cursor-pointer"
                      >
                        <div
                          className={`w-12 h-12 rounded-xl bg-gradient-to-br ${pl.accentGradient} flex items-center justify-center text-white shrink-0`}
                        >
                          <ListMusic className="w-5 h-5" />
                        </div>
                        <div className="flex-1 min-w-0">
                          <p className="text-sm font-semibold text-slate-900 dark:text-white truncate">
                            {pl.name}
                          </p>
                          <p className="text-xs text-slate-500 dark:text-slate-400 tabular-nums">
                            {pl.trackIds.length} canciones
                          </p>
                        </div>
                        <ChevronRight className="w-4 h-4 text-slate-400" />
                      </button>
                    ))}
                  </div>
                </div>
              </div>
            )}

            {/* SECCIÓN: BIBLIOTECA MUSICAL */}
            {section === 'music' && !audioPermGranted && mediaPermissionPrompted && (
              <div
                style={glassCardStyle}
                className="luma-glass rounded-3xl p-8 border border-slate-200/80 dark:border-white/15 text-center space-y-5"
              >
                <div
                  className="w-16 h-16 mx-auto rounded-full flex items-center justify-center border border-white/25"
                  style={{ background: `linear-gradient(135deg, ${accent.primary}33, ${accent.secondary}33)` }}
                >
                  <FileAudio className="w-7 h-7" style={{ color: accent.secondary }} />
                </div>
                <div className="space-y-2 max-w-md mx-auto">
                  <h2 className="font-display text-xl font-bold text-slate-900 dark:text-white">
                    Permiso necesario para tu música
                  </h2>
                  <p className="text-sm text-slate-600 dark:text-slate-300 leading-relaxed">
                    Luma Player necesita acceso de lectura a tus archivos de audio locales para escanear y organizar automáticamente tus canciones, álbumes y artistas sin conexión.
                  </p>
                </div>
                <div className="flex flex-col sm:flex-row items-center justify-center gap-3 pt-1">
                  <button
                    onClick={() => {
                      triggerHaptic(12);
                      setPermissionPromptOpen(true);
                    }}
                    className="w-full sm:w-auto inline-flex items-center justify-center gap-2 px-5 py-3 rounded-2xl text-sm font-semibold text-white shadow-lg cursor-pointer"
                    style={{ background: `linear-gradient(135deg, ${accent.primary}, ${accent.secondary})` }}
                  >
                    <LockOpen className="w-4 h-4" />
                    <span>Solicitar permisos</span>
                  </button>
                  <button
                    onClick={() => {
                      triggerHaptic(8);
                      setAppPermissionsDialogOpen(true);
                    }}
                    className="w-full sm:w-auto inline-flex items-center justify-center gap-2 px-5 py-3 rounded-2xl text-sm font-semibold bg-white/70 dark:bg-white/[0.08] border border-slate-200 dark:border-white/15 text-slate-800 dark:text-white cursor-pointer"
                  >
                    <Settings className="w-4 h-4" />
                    <span>Abrir ajustes de la aplicación</span>
                  </button>
                </div>
              </div>
            )}

            {section === 'music' && (audioPermGranted || !mediaPermissionPrompted) && (
              <div className="space-y-4">
                <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                  <h2 className="font-display text-2xl font-bold text-slate-900 dark:text-white">
                    Biblioteca musical
                  </h2>
                  <div className="flex items-center gap-2 flex-wrap">
                    <button
                      onClick={() => setOnlyFavorites((v) => !v)}
                      className={`inline-flex items-center gap-1.5 px-3 py-2 rounded-xl text-xs font-medium border transition-colors cursor-pointer ${
                        onlyFavorites
                          ? 'text-white border-transparent'
                          : 'bg-white/70 dark:bg-white/[0.06] border-slate-200 dark:border-white/15 text-slate-700 dark:text-slate-200'
                      }`}
                      style={onlyFavorites ? { backgroundColor: accent.primary } : undefined}
                    >
                      <Heart className="w-3.5 h-3.5" />
                      <span>Favoritos</span>
                    </button>

                    <select
                      aria-label="Filtrar por duración"
                      value={durationFilter}
                      onChange={(e) => setDurationFilter(e.target.value as DurationFilter)}
                      className="px-3 py-2 rounded-xl text-xs font-medium bg-white/80 dark:bg-slate-900/80 border border-slate-200 dark:border-white/15 text-slate-700 dark:text-slate-200"
                    >
                      <option value="all">Todas las duraciones</option>
                      <option value="short">Cortas (&lt; 2 min)</option>
                      <option value="medium">Normales (2 - 5 min)</option>
                      <option value="long">Largas (&gt; 5 min)</option>
                    </select>

                    <select
                      aria-label="Ordenar canciones"
                      value={sortBy}
                      onChange={(e) => setSortBy(e.target.value as SortKey)}
                      className="px-3 py-2 rounded-xl text-xs font-medium bg-white/80 dark:bg-slate-900/80 border border-slate-200 dark:border-white/15 text-slate-700 dark:text-slate-200"
                    >
                      <option value="recent">Más recientes</option>
                      <option value="title">Título (A-Z)</option>
                      <option value="artist">Artista</option>
                      <option value="album">Álbum</option>
                      <option value="duration">Duración</option>
                    </select>

                    <button
                      onClick={() => setSortAsc((v) => !v)}
                      aria-label={sortAsc ? 'Orden ascendente' : 'Orden descendente'}
                      className="p-2 rounded-xl bg-white/80 dark:bg-slate-900/80 border border-slate-200 dark:border-white/15 text-slate-700 dark:text-slate-200 cursor-pointer"
                    >
                      {sortAsc ? <ArrowUp className="w-4 h-4" /> : <ArrowDown className="w-4 h-4" />}
                    </button>
                  </div>
                </div>

                {/* Búsqueda y pestañas */}
                <div className="flex flex-col sm:flex-row gap-3">
                  <div className="relative flex-1">
                    <Search className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                    <input
                      type="text"
                      value={searchQuery}
                      onChange={(e) => setSearchQuery(e.target.value)}
                      placeholder="Buscar canciones, álbumes o artistas..."
                      className="w-full pl-10 pr-4 py-2.5 rounded-2xl text-sm luma-glass bg-white/80 dark:bg-white/[0.07] border border-slate-200/80 dark:border-white/15 text-slate-900 dark:text-white placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-sky-400/50"
                    />
                  </div>
                  <div
                    style={glassCardStyle}
                    className="relative grid grid-cols-3 p-1 rounded-2xl luma-glass-row border border-slate-200/80 dark:border-white/15 shrink-0 w-full sm:w-72"
                  >
                    <div
                      aria-hidden="true"
                      className="absolute top-1 bottom-1 left-1 rounded-xl transition-transform duration-300 ease-out shadow-sm"
                      style={{
                        width: 'calc((100% - 8px) / 3)',
                        transform: `translateX(${musicTab === 'songs' ? 0 : musicTab === 'albums' ? 100 : 200}%)`,
                        background: `linear-gradient(135deg, ${accent.primary}, ${accent.secondary})`,
                      }}
                    />
                    {[
                      { id: 'songs' as const, label: 'Canciones' },
                      { id: 'albums' as const, label: 'Álbumes' },
                      { id: 'artists' as const, label: 'Artistas' },
                    ].map((t) => (
                      <button
                        key={t.id}
                        onClick={() => {
                          triggerHaptic(8);
                          setMusicTab(t.id);
                        }}
                        className={`relative z-10 py-1.5 rounded-xl text-xs font-semibold transition-colors cursor-pointer ${
                          musicTab === t.id
                            ? 'text-white'
                            : 'text-slate-600 dark:text-slate-300'
                        }`}
                      >
                        {t.label}
                      </button>
                    ))}
                  </div>
                </div>

                {musicTab === 'songs' && (
                  <div
                    style={glassCardStyle}
                    className="luma-glass rounded-3xl border border-slate-200/80 dark:border-white/12 divide-y divide-slate-200/60 dark:divide-white/10"
                  >
                    {filteredTracks.length === 0 ? (
                      <div className="p-8 text-center space-y-2">
                        <p className="text-sm font-medium text-slate-700 dark:text-slate-200">
                          No se encontraron canciones con los filtros actuales.
                        </p>
                        <p className="text-xs text-slate-500 dark:text-slate-400">
                          Prueba limpiar la búsqueda o actualiza el escaneo automático de tu biblioteca.
                        </p>
                      </div>
                    ) : (
                      filteredTracks.map((track) => {
                        const active = !activeVideo && track.id === currentTrack?.id;
                        const isTempHi = tempHighlightId === track.id;
                        const fav = favoriteIds.includes(track.id);
                        const menuOpen = openTrackMenuId === track.id;
                        return (
                          <div
                            key={track.id}
                            className={`relative flex items-center gap-3.5 px-4 py-3 transition-colors duration-200 ${
                              isTempHi
                                ? 'bg-sky-500/20'
                                : active
                                ? 'bg-sky-500/[0.08]'
                                : 'hover:bg-slate-900/[0.03] dark:hover:bg-white/[0.04]'
                            }`}
                          >
                            <button
                              onClick={() => {
                                triggerHaptic(8);
                                triggerTempHighlight(track.id);
                                startTrack(
                                  track,
                                  filteredTracks.map((x) => x.id)
                                );
                              }}
                              className="flex items-center gap-3.5 flex-1 min-w-0 text-left cursor-pointer"
                            >
                              <img
                                src={track.coverUrl}
                                alt={track.title}
                                referrerPolicy="no-referrer"
                                className="w-11 h-11 rounded-xl object-cover shrink-0"
                              />
                              <div className="min-w-0 flex-1">
                                <p
                                  className={`text-sm font-semibold truncate ${
                                    active ? '' : 'text-slate-900 dark:text-white'
                                  }`}
                                  style={active ? { color: accent.primary } : undefined}
                                >
                                  {track.title}
                                </p>
                                <p className="text-xs text-slate-500 dark:text-slate-400 truncate">
                                  {track.artist} · {track.album}
                                </p>
                              </div>
                            </button>
                            <span className="text-xs text-slate-500 dark:text-slate-400 tabular-nums shrink-0">
                              {formatTime(track.durationSec)}
                            </span>
                            <button
                              onClick={() => {
                                triggerHaptic(14);
                                toggleFavorite(track.id);
                              }}
                              aria-label="Favorito"
                              className="p-2 rounded-lg hover:bg-slate-200/60 dark:hover:bg-white/10 cursor-pointer"
                            >
                              <Heart
                                key={`${track.id}-${fav ? 'on' : 'off'}`}
                                className={`w-4 h-4 transition-transform ${
                                  fav ? 'text-pink-500 fill-pink-500 luma-heart-pop' : 'text-slate-400'
                                }`}
                              />
                            </button>
                            <div className="relative">
                              <button
                                onClick={() =>
                                  setOpenTrackMenuId(menuOpen ? null : track.id)
                                }
                                aria-label="Opciones de pista"
                                className="p-2 rounded-lg hover:bg-slate-200/60 dark:hover:bg-white/10 text-slate-500 dark:text-slate-300 cursor-pointer"
                              >
                                <MoreVertical className="w-4 h-4" />
                              </button>
                              {menuOpen && (
                                <div className="absolute right-0 top-10 z-40 w-56 luma-glass rounded-2xl bg-white/95 dark:bg-[#0B1733]/95 border border-slate-200 dark:border-white/15 shadow-2xl py-1.5 text-xs font-medium">
                                  <button
                                    onClick={() => {
                                      setOpenTrackMenuId(null);
                                      enqueueNext(track.id);
                                    }}
                                    className="w-full flex items-center gap-2.5 px-3.5 py-2 hover:bg-slate-100 dark:hover:bg-white/10 text-left cursor-pointer"
                                  >
                                    <ListPlus className="w-3.5 h-3.5" />
                                    <span>Reproducir a continuación</span>
                                  </button>
                                  <button
                                    onClick={() => {
                                      setOpenTrackMenuId(null);
                                      enqueueEnd(track.id);
                                    }}
                                    className="w-full flex items-center gap-2.5 px-3.5 py-2 hover:bg-slate-100 dark:hover:bg-white/10 text-left cursor-pointer"
                                  >
                                    <ListMusic className="w-3.5 h-3.5" />
                                    <span>Añadir a la cola</span>
                                  </button>
                                  <button
                                    onClick={() => {
                                      setOpenTrackMenuId(null);
                                      setPlaylistPickerTrackId(track.id);
                                    }}
                                    className="w-full flex items-center gap-2.5 px-3.5 py-2 hover:bg-slate-100 dark:hover:bg-white/10 text-left cursor-pointer"
                                  >
                                    <FolderPlus className="w-3.5 h-3.5" />
                                    <span>Añadir a playlist</span>
                                  </button>
                                  <button
                                    onClick={() => {
                                      setOpenTrackMenuId(null);
                                      setEditingTrack(track);
                                      setEditTitle(track.title);
                                      setEditArtist(track.artist);
                                      setEditAlbum(track.album);
                                    }}
                                    className="w-full flex items-center gap-2.5 px-3.5 py-2 hover:bg-slate-100 dark:hover:bg-white/10 text-left cursor-pointer"
                                  >
                                    <Edit3 className="w-3.5 h-3.5" />
                                    <span>Editar metadatos</span>
                                  </button>
                                  <button
                                    onClick={() => {
                                      setOpenTrackMenuId(null);
                                      coverTargetTrackIdRef.current = track.id;
                                      trackCoverPickerRef.current?.click();
                                    }}
                                    className="w-full flex items-center gap-2.5 px-3.5 py-2 hover:bg-slate-100 dark:hover:bg-white/10 text-left cursor-pointer"
                                  >
                                    <ImageIcon className="w-3.5 h-3.5" />
                                    <span>Cambiar portada</span>
                                  </button>
                                  <button
                                    onClick={() => {
                                      setOpenTrackMenuId(null);
                                      setInfoTrack(track);
                                    }}
                                    className="w-full flex items-center gap-2.5 px-3.5 py-2 hover:bg-slate-100 dark:hover:bg-white/10 text-left cursor-pointer"
                                  >
                                    <FileAudio className="w-3.5 h-3.5" />
                                    <span>Información del archivo</span>
                                  </button>
                                </div>
                              )}
                            </div>
                          </div>
                        );
                      })
                    )}
                  </div>
                )}

                {musicTab === 'albums' && (
                  <div className="space-y-4">
                    {albums.length > 0 && (
                      <div className="flex gap-3.5 overflow-x-auto luma-carousel pb-1 snap-x">
                        {albums.slice(0, 8).map((alb) => (
                          <button
                            key={`featured-${alb.name}`}
                            onClick={() =>
                              startTrack(
                                alb.items[0],
                                alb.items.map((x) => x.id)
                              )
                            }
                            style={glassCardStyle}
                            className="text-left luma-glass rounded-2xl p-2.5 w-36 shrink-0 snap-start border border-slate-200/80 dark:border-white/12 hover:border-sky-400/50 transition-all cursor-pointer"
                          >
                            <img
                              src={alb.cover}
                              alt={alb.name}
                              referrerPolicy="no-referrer"
                              className="w-full aspect-square rounded-xl object-cover mb-2"
                            />
                            <p className="text-xs font-semibold text-slate-900 dark:text-white truncate">
                              {alb.name}
                            </p>
                            <p className="text-[11px] text-slate-500 dark:text-slate-400 tabular-nums">
                              {alb.items.length} pistas
                            </p>
                          </button>
                        ))}
                      </div>
                    )}

                    <div className="grid grid-cols-2 sm:grid-cols-3 gap-4">
                      {albums.map((alb) => (
                        <button
                          key={alb.name}
                          onClick={() =>
                            startTrack(
                              alb.items[0],
                              alb.items.map((x) => x.id)
                            )
                          }
                          style={glassCardStyle}
                          className="text-left luma-glass rounded-2xl p-3 border border-slate-200/80 dark:border-white/12 hover:border-sky-400/50 transition-all cursor-pointer"
                        >
                          <img
                            src={alb.cover}
                            alt={alb.name}
                            referrerPolicy="no-referrer"
                            className="w-full aspect-square rounded-xl object-cover mb-2.5"
                          />
                          <p className="text-sm font-semibold text-slate-900 dark:text-white truncate">
                            {alb.name}
                          </p>
                          <p className="text-xs text-slate-500 dark:text-slate-400 truncate tabular-nums">
                            {alb.artist} · {alb.items.length} pistas
                          </p>
                        </button>
                      ))}
                    </div>
                  </div>
                )}

                {musicTab === 'artists' && (
                  <div className="space-y-2.5">
                    {artists.map((art) => (
                      <button
                        key={art.name}
                        onClick={() =>
                          startTrack(
                            art.items[0],
                            art.items.map((x) => x.id)
                          )
                        }
                        style={glassCardStyle}
                        className="w-full flex items-center gap-3.5 p-3.5 rounded-2xl luma-glass border border-slate-200/80 dark:border-white/12 hover:border-sky-400/50 text-left cursor-pointer"
                      >
                        <img
                          src={art.cover}
                          alt={art.name}
                          referrerPolicy="no-referrer"
                          className="w-12 h-12 rounded-full object-cover shrink-0"
                        />
                        <div className="flex-1 min-w-0">
                          <p className="text-sm font-semibold text-slate-900 dark:text-white truncate">
                            {art.name}
                          </p>
                          <p className="text-xs text-slate-500 dark:text-slate-400 tabular-nums">
                            {art.items.length} canciones
                          </p>
                        </div>
                        <ChevronRight className="w-4 h-4 text-slate-400" />
                      </button>
                    ))}
                  </div>
                )}
              </div>
            )}

            {/* SECCIÓN: VÍDEOS */}
            {section === 'videos' && !videoPermGranted && mediaPermissionPrompted && (
              <div
                style={glassCardStyle}
                className="luma-glass rounded-3xl p-8 border border-slate-200/80 dark:border-white/15 text-center space-y-5"
              >
                <div
                  className="w-16 h-16 mx-auto rounded-full flex items-center justify-center border border-white/25"
                  style={{ background: `linear-gradient(135deg, ${accent.primary}33, ${accent.secondary}33)` }}
                >
                  <Video className="w-7 h-7" style={{ color: accent.secondary }} />
                </div>
                <div className="space-y-2 max-w-md mx-auto">
                  <h2 className="font-display text-xl font-bold text-slate-900 dark:text-white">
                    Permiso necesario para tus vídeos
                  </h2>
                  <p className="text-sm text-slate-600 dark:text-slate-300 leading-relaxed">
                    Luma Player necesita acceso de lectura a tus archivos de vídeo (MP4, MKV, WebM, MOV) para detectarlos automáticamente en tu dispositivo sin conexión.
                  </p>
                </div>
                <div className="flex flex-col sm:flex-row items-center justify-center gap-3 pt-1">
                  <button
                    onClick={() => {
                      triggerHaptic(12);
                      setPermissionPromptOpen(true);
                    }}
                    className="w-full sm:w-auto inline-flex items-center justify-center gap-2 px-5 py-3 rounded-2xl text-sm font-semibold text-white shadow-lg cursor-pointer"
                    style={{ background: `linear-gradient(135deg, ${accent.primary}, ${accent.secondary})` }}
                  >
                    <LockOpen className="w-4 h-4" />
                    <span>Solicitar permisos</span>
                  </button>
                  <button
                    onClick={() => {
                      triggerHaptic(8);
                      setAppPermissionsDialogOpen(true);
                    }}
                    className="w-full sm:w-auto inline-flex items-center justify-center gap-2 px-5 py-3 rounded-2xl text-sm font-semibold bg-white/70 dark:bg-white/[0.08] border border-slate-200 dark:border-white/15 text-slate-800 dark:text-white cursor-pointer"
                  >
                    <Settings className="w-4 h-4" />
                    <span>Abrir ajustes de la aplicación</span>
                  </button>
                </div>
              </div>
            )}

            {section === 'videos' && (videoPermGranted || !mediaPermissionPrompted) && (
              <div className="space-y-4">
                <div className="flex items-center justify-between">
                  <h2 className="font-display text-2xl font-bold text-slate-900 dark:text-white">
                    Vídeos locales
                  </h2>
                  <button
                    onClick={() => {
                      triggerHaptic(8);
                      runAutoLibraryScan();
                    }}
                    className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl text-xs font-medium bg-white/75 dark:bg-white/[0.08] border border-slate-200 dark:border-white/15 text-slate-700 dark:text-slate-200 cursor-pointer"
                  >
                    <RefreshCw className={`w-3.5 h-3.5 ${isScanningLibrary ? 'animate-spin' : ''}`} />
                    <span>{isScanningLibrary ? 'Escaneando…' : 'Actualizar biblioteca'}</span>
                  </button>
                </div>

                {videos.length === 0 ? (
                  <div
                    style={glassCardStyle}
                    className="luma-glass rounded-3xl p-8 text-center border border-slate-200/80 dark:border-white/15"
                  >
                    <p className="text-sm text-slate-500 dark:text-slate-300">
                      No hay vídeos locales cargados todavía.
                    </p>
                  </div>
                ) : (
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                    {videos.map((vid) => (
                      <button
                        key={vid.id}
                        onClick={() => startVideo(vid)}
                        style={glassCardStyle}
                        className="group text-left luma-glass rounded-2xl overflow-hidden border border-slate-200/80 dark:border-white/12 hover:border-sky-400/50 transition-all cursor-pointer"
                      >
                        <div className="relative aspect-video overflow-hidden">
                          <img
                            src={vid.posterUrl}
                            alt={vid.title}
                            referrerPolicy="no-referrer"
                            className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-300"
                          />
                          <div className="absolute inset-0 bg-black/30 flex items-center justify-center">
                            <div className="w-11 h-11 rounded-full bg-black/60 text-white flex items-center justify-center backdrop-blur-md">
                              <Play className="w-5 h-5 ml-0.5" />
                            </div>
                          </div>
                        </div>
                        <div className="p-3.5">
                          <p className="text-sm font-semibold text-slate-900 dark:text-white truncate">
                            {vid.title}
                          </p>
                          <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5 tabular-nums">
                            {formatTime(vid.durationSec)} · {vid.resolution} · {vid.sizeLabel}
                          </p>
                        </div>
                      </button>
                    ))}
                  </div>
                )}
              </div>
            )}

            {/* SECCIÓN: PLAYLISTS */}
            {section === 'playlists' && (
              <div className="space-y-4">
                {selectedPlaylist ? (
                  <>
                    <div className="flex items-center justify-between gap-3 flex-wrap">
                      <div className="flex items-center gap-2 min-w-0">
                        <button
                          onClick={() => setSelectedPlaylistId(null)}
                          className="px-3 py-1.5 rounded-xl text-xs font-medium bg-white/75 dark:bg-white/[0.08] border border-slate-200 dark:border-white/15 cursor-pointer"
                        >
                          Volver
                        </button>
                        <h2 className="font-display text-xl font-bold text-slate-900 dark:text-white truncate">
                          {selectedPlaylist.name}
                        </h2>
                      </div>
                      <div className="flex items-center gap-2">
                        <button
                          onClick={() => handleExportPlaylist(selectedPlaylist)}
                          className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl text-xs font-medium bg-white/75 dark:bg-white/[0.08] border border-slate-200 dark:border-white/15 cursor-pointer"
                        >
                          <Download className="w-3.5 h-3.5" />
                          <span>Exportar</span>
                        </button>
                        {selectedPlaylist.trackIds.length > 0 && (
                          <button
                            onClick={() => {
                              const first = tracks.find(
                                (t) => t.id === selectedPlaylist.trackIds[0]
                              );
                              if (first) startTrack(first, selectedPlaylist.trackIds);
                            }}
                            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-semibold text-white cursor-pointer"
                            style={{ backgroundColor: accent.primary }}
                          >
                            <Play className="w-3.5 h-3.5" />
                            <span>Reproducir todo</span>
                          </button>
                        )}
                      </div>
                    </div>

                    <div
                      style={glassCardStyle}
                      className="luma-glass rounded-3xl border border-slate-200/80 dark:border-white/12 divide-y divide-slate-200/60 dark:divide-white/10"
                    >
                      {selectedPlaylist.trackIds.length === 0 ? (
                        <p className="p-8 text-center text-sm text-slate-500 dark:text-slate-400">
                          Playlist vacía. Añade canciones desde el menú de cada pista en Música.
                        </p>
                      ) : (
                        selectedPlaylist.trackIds.map((tid, idx) => {
                          const tr = tracks.find((t) => t.id === tid);
                          if (!tr) return null;
                          return (
                            <div key={`${tid}-${idx}`} className="flex items-center gap-3 px-4 py-3">
                              <button
                                onClick={() => startTrack(tr, selectedPlaylist.trackIds)}
                                className="flex items-center gap-3 flex-1 min-w-0 text-left cursor-pointer"
                              >
                                <img
                                  src={tr.coverUrl}
                                  alt={tr.title}
                                  referrerPolicy="no-referrer"
                                  className="w-10 h-10 rounded-xl object-cover shrink-0"
                                />
                                <div className="min-w-0">
                                  <p className="text-sm font-semibold text-slate-900 dark:text-white truncate">
                                    {tr.title}
                                  </p>
                                  <p className="text-xs text-slate-500 dark:text-slate-400 truncate">
                                    {tr.artist}
                                  </p>
                                </div>
                              </button>
                              <button
                                onClick={() => {
                                  if (idx === 0) return;
                                  setPlaylists((prev) =>
                                    prev.map((p) => {
                                      if (p.id !== selectedPlaylist.id) return p;
                                      const arr = [...p.trackIds];
                                      const [m] = arr.splice(idx, 1);
                                      arr.splice(idx - 1, 0, m);
                                      return { ...p, trackIds: arr };
                                    })
                                  );
                                }}
                                aria-label="Subir canción"
                                className="p-1.5 text-slate-400 hover:text-slate-900 dark:hover:text-white cursor-pointer"
                              >
                                <ArrowUp className="w-4 h-4" />
                              </button>
                              <button
                                onClick={() => {
                                  if (idx === selectedPlaylist.trackIds.length - 1) return;
                                  setPlaylists((prev) =>
                                    prev.map((p) => {
                                      if (p.id !== selectedPlaylist.id) return p;
                                      const arr = [...p.trackIds];
                                      const [m] = arr.splice(idx, 1);
                                      arr.splice(idx + 1, 0, m);
                                      return { ...p, trackIds: arr };
                                    })
                                  );
                                }}
                                aria-label="Bajar canción"
                                className="p-1.5 text-slate-400 hover:text-slate-900 dark:hover:text-white cursor-pointer"
                              >
                                <ArrowDown className="w-4 h-4" />
                              </button>
                              <button
                                onClick={() =>
                                  setPlaylists((prev) =>
                                    prev.map((p) =>
                                      p.id === selectedPlaylist.id
                                        ? {
                                            ...p,
                                            trackIds: p.trackIds.filter((id) => id !== tid),
                                          }
                                        : p
                                    )
                                  )
                                }
                                aria-label="Quitar de playlist"
                                className="p-1.5 text-rose-500 hover:bg-rose-500/10 rounded-lg cursor-pointer"
                              >
                                <Trash2 className="w-4 h-4" />
                              </button>
                            </div>
                          );
                        })
                      )}
                    </div>
                  </>
                ) : (
                  <>
                    <div className="flex items-center justify-between gap-3 flex-wrap">
                      <h2 className="font-display text-2xl font-bold text-slate-900 dark:text-white">
                        Playlists
                      </h2>
                      <div className="flex items-center gap-2">
                        <button
                          onClick={() => playlistImportRef.current?.click()}
                          className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl text-xs font-medium bg-white/75 dark:bg-white/[0.08] border border-slate-200 dark:border-white/15 cursor-pointer"
                        >
                          <Upload className="w-3.5 h-3.5" />
                          <span>Importar (.json/.m3u)</span>
                        </button>
                        <button
                          onClick={() => setCreatingPlaylist(true)}
                          className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-semibold text-white cursor-pointer"
                          style={{ backgroundColor: accent.primary }}
                        >
                          <Plus className="w-4 h-4" />
                          <span>Nueva playlist</span>
                        </button>
                      </div>
                    </div>

                    {creatingPlaylist && (
                      <div
                        style={glassCardStyle}
                        className="luma-glass rounded-2xl p-4 border border-slate-200 dark:border-white/15 flex items-center gap-3"
                      >
                        <input
                          type="text"
                          value={newPlaylistName}
                          onChange={(e) => setNewPlaylistName(e.target.value)}
                          placeholder="Nombre de la playlist..."
                          className="flex-1 px-3 py-2 rounded-xl text-sm bg-white dark:bg-slate-900 border border-slate-200 dark:border-white/15"
                        />
                        <button
                          onClick={() => {
                            if (!newPlaylistName.trim()) return;
                            setPlaylists((prev) => [
                              {
                                id: `pl-${Date.now()}`,
                                name: newPlaylistName.trim(),
                                accentGradient: 'from-sky-400 to-violet-500',
                                trackIds: [],
                              },
                              ...prev,
                            ]);
                            setNewPlaylistName('');
                            setCreatingPlaylist(false);
                          }}
                          className="px-4 py-2 rounded-xl text-xs font-semibold text-white cursor-pointer"
                          style={{ backgroundColor: accent.primary }}
                        >
                          Crear
                        </button>
                        <button
                          onClick={() => setCreatingPlaylist(false)}
                          className="p-2 text-slate-500 cursor-pointer"
                          aria-label="Cancelar"
                        >
                          <X className="w-4 h-4" />
                        </button>
                      </div>
                    )}

                    <div className="space-y-3">
                      {playlists.map((pl) => (
                        <div
                          key={pl.id}
                          style={glassCardStyle}
                          className="flex items-center gap-3.5 p-3.5 rounded-2xl luma-glass border border-slate-200/80 dark:border-white/12"
                        >
                          <button
                            onClick={() => setSelectedPlaylistId(pl.id)}
                            className="flex items-center gap-3.5 flex-1 min-w-0 text-left cursor-pointer"
                          >
                            <div
                              className={`w-12 h-12 rounded-xl bg-gradient-to-br ${pl.accentGradient} flex items-center justify-center text-white shrink-0`}
                            >
                              <ListMusic className="w-5 h-5" />
                            </div>
                            <div className="min-w-0">
                              <p className="text-sm font-semibold text-slate-900 dark:text-white truncate">
                                {pl.name}
                              </p>
                              <p className="text-xs text-slate-500 dark:text-slate-400 tabular-nums">
                                {pl.trackIds.length} canciones
                              </p>
                            </div>
                          </button>
                          <button
                            onClick={() => {
                              const first = tracks.find((t) => t.id === pl.trackIds[0]);
                              if (first) startTrack(first, pl.trackIds);
                            }}
                            aria-label="Reproducir playlist"
                            className="p-2 rounded-xl hover:bg-slate-200/60 dark:hover:bg-white/10 cursor-pointer"
                            style={{ color: accent.primary }}
                          >
                            <Play className="w-4 h-4" />
                          </button>
                          <button
                            onClick={() => {
                              setRenamingPlaylist(pl);
                              setRenameText(pl.name);
                            }}
                            aria-label="Renombrar playlist"
                            className="p-2 rounded-xl text-slate-500 hover:bg-slate-200/60 dark:hover:bg-white/10 cursor-pointer"
                          >
                            <Edit3 className="w-4 h-4" />
                          </button>
                          <button
                            onClick={() => handleExportPlaylist(pl)}
                            aria-label="Exportar playlist"
                            className="p-2 rounded-xl text-slate-500 hover:bg-slate-200/60 dark:hover:bg-white/10 cursor-pointer"
                          >
                            <Download className="w-4 h-4" />
                          </button>
                          <button
                            onClick={() =>
                              setPlaylists((prev) => prev.filter((x) => x.id !== pl.id))
                            }
                            aria-label="Eliminar playlist"
                            className="p-2 rounded-xl text-rose-500 hover:bg-rose-500/10 cursor-pointer"
                          >
                            <Trash2 className="w-4 h-4" />
                          </button>
                        </div>
                      ))}
                    </div>
                  </>
                )}
              </div>
            )}

            {/* SECCIÓN: COLA */}
            {section === 'queue' && (
              <div className="space-y-4">
                <div className="flex items-center justify-between gap-3 flex-wrap">
                  <div>
                    <h2 className="font-display text-2xl font-bold text-slate-900 dark:text-white">
                      Cola de reproducción
                    </h2>
                    <p className="text-xs text-slate-500 dark:text-slate-400">
                      Arrastra desde el icono lateral o usa las flechas para reordenar
                    </p>
                  </div>
                  <div className="flex items-center gap-2">
                    {currentTrack && queueTracks.some((q) => q.id === currentTrack.id) && (
                      <button
                        onClick={() => {
                          triggerHaptic(8);
                          const targetEl = queueRowRefs.current[currentTrack.id];
                          targetEl?.scrollIntoView({ behavior: 'smooth', block: 'center' });
                          triggerTempHighlight(currentTrack.id);
                        }}
                        style={glassCardStyle}
                        className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl luma-glass-row border border-slate-200/80 dark:border-white/15 text-xs font-semibold cursor-pointer"
                      >
                        <Crosshair className="w-3.5 h-3.5" style={{ color: accent.primary }} />
                        <span>Ir a la pista actual</span>
                      </button>
                    )}
                    <button
                      onClick={() => {
                        triggerHaptic(10);
                        setQueueIds([]);
                      }}
                      className="text-xs font-medium text-rose-500 hover:underline cursor-pointer px-2"
                    >
                      Vaciar cola
                    </button>
                  </div>
                </div>

                <div
                  style={glassCardStyle}
                  className="luma-glass rounded-3xl border border-slate-200/80 dark:border-white/12 divide-y divide-slate-200/60 dark:divide-white/10"
                >
                  {queueTracks.length === 0 ? (
                    <p className="p-8 text-center text-sm text-slate-500 dark:text-slate-400">
                      La cola está vacía. Selecciona una canción en Música.
                    </p>
                  ) : (
                    queueTracks.map((tr, idx) => {
                      const active = !activeVideo && tr.id === currentTrack?.id;
                      const isDragging = dragQueueIdx === idx;
                      const isTempHi = tempHighlightId === tr.id;
                      return (
                        <div
                          key={`${tr.id}-${idx}`}
                          ref={(el) => {
                            if (el) queueRowRefs.current[tr.id] = el;
                          }}
                          draggable
                          onDragStart={() => {
                            triggerHaptic(14);
                            setDragQueueIdx(idx);
                          }}
                          onDragOver={(e) => {
                            e.preventDefault();
                            if (dragQueueIdx !== null && dragQueueIdx !== idx) {
                              moveQueueItem(dragQueueIdx, idx);
                              setDragQueueIdx(idx);
                              triggerHaptic(8);
                            }
                          }}
                          onDragEnd={() => setDragQueueIdx(null)}
                          className={`flex items-center gap-3 px-4 py-3 transition-all duration-200 ${
                            isDragging
                              ? 'scale-[1.01] bg-sky-500/20 shadow-lg'
                              : isTempHi
                              ? 'bg-sky-500/18'
                              : active
                              ? 'bg-sky-500/[0.08]'
                              : ''
                          }`}
                        >
                          <span
                            className="p-1 text-slate-400 cursor-grab active:cursor-grabbing shrink-0"
                            title="Arrastrar para reordenar"
                          >
                            <GripVertical className="w-4 h-4" />
                          </span>
                          <button
                            onClick={() => {
                              triggerHaptic(8);
                              triggerTempHighlight(tr.id);
                              startTrack(tr);
                            }}
                            className="flex items-center gap-3 flex-1 min-w-0 text-left cursor-pointer"
                          >
                            <img
                              src={tr.coverUrl}
                              alt={tr.title}
                              referrerPolicy="no-referrer"
                              className="w-10 h-10 rounded-xl object-cover shrink-0"
                            />
                            <div className="min-w-0">
                              <p
                                className={`text-sm font-semibold truncate ${
                                  active ? '' : 'text-slate-900 dark:text-white'
                                }`}
                                style={active ? { color: accent.primary } : undefined}
                              >
                                {tr.title}
                              </p>
                              <p className="text-xs text-slate-500 dark:text-slate-400 truncate tabular-nums">
                                {tr.artist} · {formatTime(tr.durationSec)}
                              </p>
                            </div>
                          </button>
                          <button
                            onClick={() => {
                              triggerHaptic(8);
                              moveQueueItem(idx, idx - 1);
                            }}
                            disabled={idx === 0}
                            aria-label="Mover arriba"
                            className="p-1.5 text-slate-400 hover:text-slate-900 dark:hover:text-white disabled:opacity-30 cursor-pointer"
                          >
                            <ArrowUp className="w-4 h-4" />
                          </button>
                          <button
                            onClick={() => {
                              triggerHaptic(8);
                              moveQueueItem(idx, idx + 1);
                            }}
                            disabled={idx === queueTracks.length - 1}
                            aria-label="Mover abajo"
                            className="p-1.5 text-slate-400 hover:text-slate-900 dark:hover:text-white disabled:opacity-30 cursor-pointer"
                          >
                            <ArrowDown className="w-4 h-4" />
                          </button>
                          <button
                            onClick={() => {
                              triggerHaptic(10);
                              setQueueIds((prev) => prev.filter((_, i) => i !== idx));
                            }}
                            aria-label="Quitar de la cola"
                            className="p-1.5 text-slate-400 hover:text-rose-500 cursor-pointer"
                          >
                            <X className="w-4 h-4" />
                          </button>
                        </div>
                      );
                    })
                  )}
                </div>
              </div>
            )}

            {/* SECCIÓN: ECUALIZADOR */}
            {section === 'equalizer' && (
              <div className="space-y-5">
                <div className="flex items-center justify-between">
                  <h2 className="font-display text-2xl font-bold text-slate-900 dark:text-white">
                    Ecualizador
                  </h2>
                  <button
                    onClick={() =>
                      setEqConfig((prev) => ({ ...prev, enabled: !prev.enabled }))
                    }
                    className={`px-4 py-1.5 rounded-full text-xs font-semibold text-white transition-colors cursor-pointer ${
                      eqConfig.enabled ? '' : 'bg-slate-400 dark:bg-slate-700'
                    }`}
                    style={eqConfig.enabled ? { backgroundColor: accent.primary } : undefined}
                  >
                    {eqConfig.enabled ? 'Activado' : 'Desactivado'}
                  </button>
                </div>

                <div className="flex items-center justify-between gap-3">
                  <select
                    aria-label="Preajuste de ecualización"
                    value={eqConfig.preset}
                    onChange={(e) => {
                      const name = e.target.value;
                      setEqConfig((prev) => ({
                        ...prev,
                        preset: name,
                        bandsDb: EQ_PRESETS[name] ?? prev.bandsDb,
                      }));
                    }}
                    style={glassCardStyle}
                    className="flex-1 px-4 py-2.5 rounded-2xl text-sm font-medium luma-glass border border-slate-200 dark:border-white/15"
                  >
                    {Object.keys(EQ_PRESETS).map((name) => (
                      <option key={name} value={name} className="text-slate-900">
                        {name}
                      </option>
                    ))}
                  </select>
                  <button
                    onClick={() =>
                      setEqConfig({
                        enabled: true,
                        preset: 'Normal',
                        bandsDb: EQ_PRESETS.Normal,
                        bassBoost: 0,
                        effect3D: 0,
                      })
                    }
                    style={glassCardStyle}
                    className="p-2.5 rounded-2xl luma-glass border border-slate-200 dark:border-white/15 hover:border-sky-400/50 cursor-pointer"
                    aria-label="Restablecer ecualizador"
                  >
                    <RotateCcw className="w-4 h-4" />
                  </button>
                </div>

                <div
                  style={glassCardStyle}
                  className="luma-glass rounded-3xl p-5 border border-slate-200/80 dark:border-white/15"
                >
                  <div className="grid grid-cols-10 gap-1.5 sm:gap-3 items-end">
                    {EQ_FREQUENCIES.map((freq, idx) => {
                      const db = eqConfig.bandsDb[idx] ?? 0;
                      const pct = ((db + 12) / 24) * 100;
                      return (
                        <div key={freq} className="flex flex-col items-center gap-2.5">
                          <span className="text-[10px] font-mono tabular-nums text-slate-500 dark:text-slate-400">
                            {db > 0 ? `+${db.toFixed(0)}` : db.toFixed(0)}
                          </span>
                          <div className="relative h-40 w-6 flex items-center justify-center">
                            <div className="w-1.5 h-full rounded-full bg-slate-200 dark:bg-white/15 overflow-hidden flex flex-col justify-end">
                              <div
                                className="w-full rounded-full transition-all duration-100"
                                style={{
                                  height: `${pct}%`,
                                  background: eqConfig.enabled
                                    ? `linear-gradient(to top, ${accent.primary}, ${accent.secondary})`
                                    : '#64748b',
                                }}
                              />
                            </div>
                            <input
                              type="range"
                              min={-12}
                              max={12}
                              step={0.5}
                              value={db}
                              disabled={!eqConfig.enabled}
                              aria-label={`Banda ${freq} Hz`}
                              onChange={(e) => {
                                const val = Number(e.target.value);
                                setEqConfig((prev) => {
                                  const bands = [...prev.bandsDb];
                                  bands[idx] = val;
                                  return {
                                    ...prev,
                                    preset: 'Personalizado',
                                    bandsDb: bands,
                                  };
                                });
                              }}
                              className="absolute w-40 h-6 opacity-0 cursor-pointer -rotate-90"
                            />
                            <div
                              className="pointer-events-none absolute w-3.5 h-3.5 rounded-full bg-white shadow-md border border-slate-300 dark:border-white/50"
                              style={{ bottom: `calc(${pct}% - 7px)` }}
                            />
                          </div>
                          <span className="text-[10px] font-medium text-slate-600 dark:text-slate-300">
                            {freq}
                          </span>
                        </div>
                      );
                    })}
                  </div>
                </div>

                <div
                  style={glassCardStyle}
                  className="luma-glass rounded-3xl p-6 border border-slate-200/80 dark:border-white/15 flex items-center justify-evenly"
                >
                  <RotaryKnob
                    label="Refuerzo de graves"
                    value={eqConfig.bassBoost}
                    accentPrimary={accent.primary}
                    accentSecondary={accent.secondary}
                    onChange={(v) => setEqConfig((prev) => ({ ...prev, bassBoost: v }))}
                  />
                  <RotaryKnob
                    label="Efecto 3D"
                    value={eqConfig.effect3D}
                    accentPrimary={accent.primary}
                    accentSecondary={accent.secondary}
                    onChange={(v) => setEqConfig((prev) => ({ ...prev, effect3D: v }))}
                  />
                </div>

                <div className="flex flex-wrap gap-2">
                  {Object.keys(EQ_PRESETS).map((name) => {
                    const active = eqConfig.preset === name;
                    return (
                      <button
                        key={name}
                        onClick={() =>
                          setEqConfig((prev) => ({
                            ...prev,
                            preset: name,
                            bandsDb: EQ_PRESETS[name],
                          }))
                        }
                        className={`px-4 py-2 rounded-xl text-xs font-semibold border transition-colors cursor-pointer ${
                          active
                            ? 'text-white border-transparent'
                            : 'bg-white/70 dark:bg-white/[0.06] border-slate-200 dark:border-white/15 text-slate-700 dark:text-slate-300'
                        }`}
                        style={active ? { backgroundColor: accent.primary } : undefined}
                      >
                        {name}
                      </button>
                    );
                  })}
                </div>
              </div>
            )}

            {/* SECCIÓN: CONFIGURACIÓN */}
            {section === 'settings' && (
              <div className="space-y-5">
                <h2 className="font-display text-2xl font-bold text-slate-900 dark:text-white">
                  Configuración
                </h2>

                {/* 1. Apariencia */}
                <div className="space-y-2">
                  <p className="text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400 px-1">
                    Apariencia
                  </p>
                  <div
                    style={glassCardStyle}
                    className="luma-glass rounded-3xl p-5 border border-slate-200/80 dark:border-white/15 space-y-5"
                  >
                    <div className="flex items-center justify-between gap-4 flex-wrap">
                      <div>
                        <p className="text-sm font-semibold text-slate-900 dark:text-white">Tema</p>
                        <p className="text-xs text-slate-500 dark:text-slate-400">
                          Modo Claro, Oscuro o Automático
                        </p>
                      </div>
                      <div className="flex items-center gap-2.5">
                        {[
                          { id: 'light' as ThemeMode, label: 'Claro', bg: 'from-sky-100 to-blue-200' },
                          { id: 'dark' as ThemeMode, label: 'Oscuro', bg: 'from-[#06122B] to-[#193C7A]' },
                          { id: 'auto' as ThemeMode, label: 'Auto', bg: 'from-sky-100 to-[#0A1D42]' },
                        ].map((t) => (
                          <button
                            key={t.id}
                            onClick={() => setThemeMode(t.id)}
                            className="flex flex-col items-center gap-1 cursor-pointer"
                          >
                            <span
                              className={`w-12 h-9 rounded-xl bg-gradient-to-br ${t.bg} border-2 transition-all ${
                                themeMode === t.id
                                  ? 'border-sky-400 scale-105'
                                  : 'border-slate-300/60 dark:border-white/15'
                              }`}
                            />
                            <span className="text-[11px] font-medium text-slate-600 dark:text-slate-300">
                              {t.label}
                            </span>
                          </button>
                        ))}
                      </div>
                    </div>

                    {/* Fondo personalizado */}
                    <div className="space-y-3 pt-1 border-t border-slate-200/60 dark:border-white/10">
                      <p className="text-sm font-semibold text-slate-900 dark:text-white">
                        Fondo personalizado
                      </p>
                      <div className="flex items-center gap-3">
                        <div className="w-14 h-14 rounded-2xl overflow-hidden bg-slate-200 dark:bg-white/10 border border-white/20 flex items-center justify-center shrink-0">
                          {appearance.customBgDataUrl ? (
                            <img
                              src={appearance.customBgDataUrl}
                              alt="Fondo actual"
                              className="w-full h-full object-cover"
                            />
                          ) : (
                            <ImageIcon className="w-5 h-5 text-slate-400" />
                          )}
                        </div>
                        <div className="flex-1 min-w-0">
                          <p className="text-xs font-medium text-slate-800 dark:text-slate-200">
                            {appearance.customBgDataUrl
                              ? 'Imagen personalizada activa'
                              : 'Fondo dinámico predeterminado'}
                          </p>
                          <p className="text-[11px] text-slate-500 dark:text-slate-400">
                            Se conserva automáticamente al cerrar y abrir Luma Player
                          </p>
                        </div>
                        <button
                          onClick={() => bgPickerRef.current?.click()}
                          className="px-3 py-1.5 rounded-xl text-xs font-semibold text-white cursor-pointer"
                          style={{ backgroundColor: accent.primary }}
                        >
                          {appearance.customBgDataUrl ? 'Cambiar' : 'Elegir'}
                        </button>
                        {appearance.customBgDataUrl && (
                          <button
                            onClick={() =>
                              setAppearance((prev) => ({ ...prev, customBgDataUrl: null }))
                            }
                            aria-label="Eliminar fondo"
                            className="p-2 rounded-xl text-rose-500 hover:bg-rose-500/10 cursor-pointer"
                          >
                            <Trash2 className="w-4 h-4" />
                          </button>
                        )}
                      </div>

                      <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 pt-2">
                        <div>
                          <div className="flex justify-between text-xs mb-1">
                            <span>Desenfoque del fondo</span>
                            <span className="tabular-nums font-semibold" style={{ color: accent.primary }}>
                              {Math.round(appearance.bgBlur * 100)}%
                            </span>
                          </div>
                          <input
                            type="range"
                            min={0}
                            max={1}
                            step={0.02}
                            value={appearance.bgBlur}
                            onChange={(e) =>
                              setAppearance((prev) => ({ ...prev, bgBlur: Number(e.target.value) }))
                            }
                            className="luma-slider w-full"
                            style={{
                              background: `linear-gradient(to right, ${accent.primary} ${appearance.bgBlur * 100}%, rgba(148,163,184,0.28) 0%)`,
                            }}
                          />
                        </div>

                        <div>
                          <div className="flex justify-between text-xs mb-1">
                            <span>Oscurecimiento</span>
                            <span className="tabular-nums font-semibold" style={{ color: accent.primary }}>
                              {Math.round(appearance.bgDim * 100)}%
                            </span>
                          </div>
                          <input
                            type="range"
                            min={0.05}
                            max={0.85}
                            step={0.02}
                            value={appearance.bgDim}
                            onChange={(e) =>
                              setAppearance((prev) => ({ ...prev, bgDim: Number(e.target.value) }))
                            }
                            className="luma-slider w-full"
                            style={{
                              background: `linear-gradient(to right, ${accent.primary} ${((appearance.bgDim - 0.05) / 0.8) * 100}%, rgba(148,163,184,0.28) 0%)`,
                            }}
                          />
                        </div>

                        <div>
                          <div className="flex justify-between text-xs mb-1">
                            <span>Brillo del fondo</span>
                            <span className="tabular-nums font-semibold" style={{ color: accent.primary }}>
                              {Math.round(appearance.bgBrightness * 100)}%
                            </span>
                          </div>
                          <input
                            type="range"
                            min={0.45}
                            max={1.3}
                            step={0.02}
                            value={appearance.bgBrightness}
                            onChange={(e) =>
                              setAppearance((prev) => ({
                                ...prev,
                                bgBrightness: Number(e.target.value),
                              }))
                            }
                            className="luma-slider w-full"
                            style={{
                              background: `linear-gradient(to right, ${accent.primary} ${((appearance.bgBrightness - 0.45) / 0.85) * 100}%, rgba(148,163,184,0.28) 0%)`,
                            }}
                          />
                        </div>

                        <div>
                          <div className="flex justify-between text-xs mb-1">
                            <span>Opacidad de tarjetas cristal</span>
                            <span className="tabular-nums font-semibold" style={{ color: accent.primary }}>
                              {Math.round(appearance.cardOpacity * 100)}%
                            </span>
                          </div>
                          <input
                            type="range"
                            min={0.25}
                            max={0.95}
                            step={0.02}
                            value={appearance.cardOpacity}
                            onChange={(e) =>
                              setAppearance((prev) => ({
                                ...prev,
                                cardOpacity: Number(e.target.value),
                              }))
                            }
                            className="luma-slider w-full"
                            style={{
                              background: `linear-gradient(to right, ${accent.primary} ${((appearance.cardOpacity - 0.25) / 0.7) * 100}%, rgba(148,163,184,0.28) 0%)`,
                            }}
                          />
                        </div>

                        <div>
                          <div className="flex justify-between text-xs mb-1">
                            <span>Desenfoque cristal (Liquid Glass)</span>
                            <span className="tabular-nums font-semibold" style={{ color: accent.primary }}>
                              {Math.round(appearance.glassBlur * 100)}%
                            </span>
                          </div>
                          <input
                            type="range"
                            min={0}
                            max={1}
                            step={0.02}
                            value={appearance.glassBlur}
                            onChange={(e) =>
                              setAppearance((prev) => ({
                                ...prev,
                                glassBlur: Number(e.target.value),
                              }))
                            }
                            className="luma-slider w-full"
                            style={{
                              background: `linear-gradient(to right, ${accent.primary} ${appearance.glassBlur * 100}%, rgba(148,163,184,0.28) 0%)`,
                            }}
                          />
                        </div>
                      </div>
                    </div>

                    <div className="space-y-2.5">
                      <p className="text-sm font-semibold text-slate-900 dark:text-white">
                        Acento de color
                      </p>
                      <div className="flex items-center gap-3 flex-wrap">
                        {ACCENT_OPTIONS.map((opt) => (
                          <button
                            key={opt.id}
                            onClick={() => {
                              triggerHaptic(8);
                              setAccentId(opt.id);
                            }}
                            aria-label={opt.label}
                            className={`w-8 h-8 rounded-full border-2 transition-transform cursor-pointer ${
                              accentId === opt.id
                                ? 'border-white scale-110 ring-2 ring-sky-400'
                                : 'border-white/30'
                            }`}
                            style={{ backgroundColor: opt.primary }}
                          />
                        ))}
                      </div>
                    </div>

                    <button
                      onClick={() => {
                        triggerHaptic(14);
                        setAppearance(DEFAULT_APPEARANCE);
                        setThemeMode('dark');
                        setAccentId('sky');
                        showNotice('Apariencia predeterminada restaurada.');
                      }}
                      className="w-full py-2.5 rounded-2xl bg-slate-900/5 dark:bg-white/10 hover:bg-slate-900/10 dark:hover:bg-white/15 text-xs font-semibold flex items-center justify-center gap-2 cursor-pointer"
                    >
                      <RotateCcw className="w-3.5 h-3.5" />
                      <span>Restaurar apariencia predeterminada</span>
                    </button>
                  </div>
                </div>

                {/* 1b. Movimiento y efectos */}
                <div className="space-y-2">
                  <p className="text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400 px-1">
                    Movimiento y efectos
                  </p>
                  <div
                    style={glassCardStyle}
                    className="luma-glass rounded-3xl border border-slate-200/80 dark:border-white/15 divide-y divide-slate-200/60 dark:divide-white/10"
                  >
                    <div className="flex items-center justify-between px-5 py-4 gap-3">
                      <div className="flex items-center gap-3">
                        <Sparkles className="w-4 h-4 shrink-0" style={{ color: accent.primary }} />
                        <div>
                          <p className="text-sm font-semibold">Animaciones globales</p>
                          <p className="text-xs text-slate-500 dark:text-slate-400">
                            Transiciones fluidas entre secciones, tarjetas y botones
                          </p>
                        </div>
                      </div>
                      <button
                        onClick={() => {
                          triggerHaptic(8);
                          setAppearance((p) => ({ ...p, animationsEnabled: !p.animationsEnabled }));
                        }}
                        className={`px-3.5 py-1.5 rounded-xl text-xs font-semibold cursor-pointer ${
                          appearance.animationsEnabled
                            ? 'text-white'
                            : 'bg-slate-200 dark:bg-white/10 text-slate-600 dark:text-slate-300'
                        }`}
                        style={appearance.animationsEnabled ? { backgroundColor: accent.primary } : undefined}
                      >
                        {appearance.animationsEnabled ? 'Activado' : 'Desactivado'}
                      </button>
                    </div>

                    <div className="px-5 py-4 space-y-2">
                      <p className="text-sm font-semibold">Intensidad de animaciones</p>
                      <div className="grid grid-cols-3 gap-1.5 p-1 rounded-2xl bg-slate-900/5 dark:bg-white/[0.05]">
                        {(
                          [
                            ['full', 'Completa'],
                            ['balanced', 'Equilibrada'],
                            ['minimal', 'Mínima'],
                          ] as [MotionIntensity, string][]
                        ).map(([val, label]) => (
                          <button
                            key={val}
                            onClick={() => {
                              triggerHaptic(8);
                              setAppearance((p) => ({ ...p, motionIntensity: val }));
                            }}
                            className={`py-2 rounded-xl text-xs font-semibold transition-colors cursor-pointer ${
                              appearance.motionIntensity === val
                                ? 'text-white shadow-sm'
                                : 'text-slate-600 dark:text-slate-300'
                            }`}
                            style={appearance.motionIntensity === val ? { backgroundColor: accent.primary } : undefined}
                          >
                            {label}
                          </button>
                        ))}
                      </div>
                    </div>

                    <div className="px-5 py-4 space-y-2">
                      <div className="flex items-center gap-2">
                        <Hand className="w-4 h-4" style={{ color: accent.primary }} />
                        <p className="text-sm font-semibold">Sensibilidad de gestos al deslizar</p>
                      </div>
                      <div className="grid grid-cols-3 gap-1.5 p-1 rounded-2xl bg-slate-900/5 dark:bg-white/[0.05]">
                        {(
                          [
                            ['low', 'Baja'],
                            ['medium', 'Media'],
                            ['high', 'Alta'],
                          ] as [GestureSensitivity, string][]
                        ).map(([val, label]) => (
                          <button
                            key={val}
                            onClick={() => {
                              triggerHaptic(8);
                              setAppearance((p) => ({ ...p, gestureSensitivity: val }));
                            }}
                            className={`py-2 rounded-xl text-xs font-semibold transition-colors cursor-pointer ${
                              appearance.gestureSensitivity === val
                                ? 'text-white shadow-sm'
                                : 'text-slate-600 dark:text-slate-300'
                            }`}
                            style={appearance.gestureSensitivity === val ? { backgroundColor: accent.primary } : undefined}
                          >
                            {label}
                          </button>
                        ))}
                      </div>
                    </div>

                    <div className="px-5 py-4 space-y-3">
                      <div className="flex items-center justify-between gap-3">
                        <div className="flex items-center gap-3">
                          <Waves className="w-4 h-4 shrink-0" style={{ color: accent.primary }} />
                          <div>
                            <p className="text-sm font-semibold">Visualizador de audio</p>
                            <p className="text-xs text-slate-500 dark:text-slate-400">
                              Reacción en tiempo real al espectro musical
                            </p>
                          </div>
                        </div>
                        <button
                          onClick={() => {
                            triggerHaptic(8);
                            setAppearance((p) => ({ ...p, visualizerEnabled: !p.visualizerEnabled }));
                          }}
                          className={`px-3.5 py-1.5 rounded-xl text-xs font-semibold cursor-pointer ${
                            appearance.visualizerEnabled
                              ? 'text-white'
                              : 'bg-slate-200 dark:bg-white/10 text-slate-600 dark:text-slate-300'
                          }`}
                          style={appearance.visualizerEnabled ? { backgroundColor: accent.primary } : undefined}
                        >
                          {appearance.visualizerEnabled ? 'Activo' : 'Inactivo'}
                        </button>
                      </div>
                      <div className="flex flex-wrap gap-1.5">
                        {(['spectrum', 'bars', 'waveform', 'circular', 'animated_waves'] as VisualizerMode[]).map(
                          (m) => (
                            <button
                              key={m}
                              onClick={() => {
                                triggerHaptic(8);
                                setVisualizerMode(m);
                              }}
                              className={`px-3 py-1.5 rounded-xl text-[11px] font-semibold border transition-colors cursor-pointer ${
                                visualizerMode === m
                                  ? 'text-white border-transparent'
                                  : 'bg-white/70 dark:bg-white/[0.06] border-slate-200 dark:border-white/15 text-slate-600 dark:text-slate-300'
                              }`}
                              style={visualizerMode === m ? { backgroundColor: accent.primary } : undefined}
                            >
                              {visualizerLabels[m]}
                            </button>
                          )
                        )}
                      </div>
                    </div>

                    <div className="flex items-center justify-between px-5 py-4 gap-3">
                      <div className="flex items-center gap-3">
                        <Smartphone className="w-4 h-4 shrink-0" style={{ color: accent.primary }} />
                        <div>
                          <p className="text-sm font-semibold">Efectos hápticos</p>
                          <p className="text-xs text-slate-500 dark:text-slate-400">
                            Vibración sutil al cambiar de pista, favoritos y pestañas
                          </p>
                        </div>
                      </div>
                      <button
                        onClick={() => {
                          const next = !appearance.hapticsEnabled;
                          setAppearance((p) => ({ ...p, hapticsEnabled: next }));
                          if (next && typeof navigator !== 'undefined') navigator.vibrate?.(14);
                        }}
                        className={`px-3.5 py-1.5 rounded-xl text-xs font-semibold cursor-pointer ${
                          appearance.hapticsEnabled
                            ? 'text-white'
                            : 'bg-slate-200 dark:bg-white/10 text-slate-600 dark:text-slate-300'
                        }`}
                        style={appearance.hapticsEnabled ? { backgroundColor: accent.primary } : undefined}
                      >
                        {appearance.hapticsEnabled ? 'Activo' : 'Inactivo'}
                      </button>
                    </div>

                    <div className="flex items-center justify-between px-5 py-4 gap-3">
                      <div className="flex items-center gap-3">
                        <ImageIcon className="w-4 h-4 shrink-0" style={{ color: accent.primary }} />
                        <div>
                          <p className="text-sm font-semibold">Animación de portadas</p>
                          <p className="text-xs text-slate-500 dark:text-slate-400">
                            Desplazamiento direccional y halo respiratorio
                          </p>
                        </div>
                      </div>
                      <button
                        onClick={() => {
                          triggerHaptic(8);
                          setAppearance((p) => ({ ...p, artworkAnimation: !p.artworkAnimation }));
                        }}
                        className={`px-3.5 py-1.5 rounded-xl text-xs font-semibold cursor-pointer ${
                          appearance.artworkAnimation
                            ? 'text-white'
                            : 'bg-slate-200 dark:bg-white/10 text-slate-600 dark:text-slate-300'
                        }`}
                        style={appearance.artworkAnimation ? { backgroundColor: accent.primary } : undefined}
                      >
                        {appearance.artworkAnimation ? 'Activo' : 'Inactivo'}
                      </button>
                    </div>

                    <div className="flex items-center justify-between px-5 py-4 gap-3">
                      <div className="flex items-center gap-3">
                        <Sun className="w-4 h-4 shrink-0" style={{ color: accent.primary }} />
                        <div>
                          <p className="text-sm font-semibold">Fondo dinámico y reflejos cristal</p>
                          <p className="text-xs text-slate-500 dark:text-slate-400">
                            Orbes de color adaptativos e iluminación en bordes
                          </p>
                        </div>
                      </div>
                      <button
                        onClick={() => {
                          triggerHaptic(8);
                          setAppearance((p) => ({
                            ...p,
                            dynamicBackground: !p.dynamicBackground,
                            lightingEffects: !p.lightingEffects,
                          }));
                        }}
                        className={`px-3.5 py-1.5 rounded-xl text-xs font-semibold cursor-pointer ${
                          appearance.dynamicBackground && appearance.lightingEffects
                            ? 'text-white'
                            : 'bg-slate-200 dark:bg-white/10 text-slate-600 dark:text-slate-300'
                        }`}
                        style={
                          appearance.dynamicBackground && appearance.lightingEffects
                            ? { backgroundColor: accent.primary }
                            : undefined
                        }
                      >
                        {appearance.dynamicBackground && appearance.lightingEffects ? 'Activo' : 'Inactivo'}
                      </button>
                    </div>

                    <div className="flex items-center justify-between px-5 py-4 gap-3">
                      <div className="flex items-center gap-3">
                        <Eye className="w-4 h-4 shrink-0" style={{ color: accent.primary }} />
                        <div>
                          <p className="text-sm font-semibold">Modo movimiento reducido</p>
                          <p className="text-xs text-slate-500 dark:text-slate-400">
                            Sustituye desplazamientos largos por transiciones discretas
                          </p>
                        </div>
                      </div>
                      <button
                        onClick={() => {
                          triggerHaptic(8);
                          setAppearance((p) => ({ ...p, reducedMotion: !p.reducedMotion }));
                        }}
                        className={`px-3.5 py-1.5 rounded-xl text-xs font-semibold cursor-pointer ${
                          appearance.reducedMotion
                            ? 'text-white'
                            : 'bg-slate-200 dark:bg-white/10 text-slate-600 dark:text-slate-300'
                        }`}
                        style={appearance.reducedMotion ? { backgroundColor: accent.primary } : undefined}
                      >
                        {appearance.reducedMotion ? 'Activo' : 'Inactivo'}
                      </button>
                    </div>

                    <div className="flex items-center justify-between px-5 py-4 gap-3">
                      <div className="flex items-center gap-3">
                        <Battery className="w-4 h-4 shrink-0" style={{ color: accent.primary }} />
                        <div>
                          <p className="text-sm font-semibold">Modo ahorro de batería</p>
                          <p className="text-xs text-slate-500 dark:text-slate-400">
                            Reduce desenfoque en vivo, orbes y renderizado continuo
                          </p>
                        </div>
                      </div>
                      <button
                        onClick={() => {
                          triggerHaptic(8);
                          setAppearance((p) => ({ ...p, batterySaver: !p.batterySaver }));
                        }}
                        className={`px-3.5 py-1.5 rounded-xl text-xs font-semibold cursor-pointer ${
                          appearance.batterySaver
                            ? 'text-white'
                            : 'bg-slate-200 dark:bg-white/10 text-slate-600 dark:text-slate-300'
                        }`}
                        style={appearance.batterySaver ? { backgroundColor: accent.primary } : undefined}
                      >
                        {appearance.batterySaver ? 'Activo' : 'Inactivo'}
                      </button>
                    </div>
                  </div>
                </div>

                {/* 2. Reproducción */}
                <div className="space-y-2">
                  <p className="text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400 px-1">
                    Reproducción
                  </p>
                  <div
                    style={glassCardStyle}
                    className="luma-glass rounded-3xl border border-slate-200/80 dark:border-white/15 divide-y divide-slate-200/60 dark:divide-white/10"
                  >
                    <div className="px-5 py-4 space-y-2">
                      <div className="flex justify-between text-sm font-semibold">
                        <span>Crossfade entre pistas</span>
                        <span className="text-xs tabular-nums" style={{ color: accent.primary }}>
                          {playbackSettings.crossfadeSec === 0
                            ? 'Desactivado'
                            : `${playbackSettings.crossfadeSec} s`}
                        </span>
                      </div>
                      <input
                        type="range"
                        min={0}
                        max={12}
                        step={1}
                        value={playbackSettings.crossfadeSec}
                        onChange={(e) =>
                          setPlaybackSettings((p) => ({
                            ...p,
                            crossfadeSec: Number(e.target.value),
                          }))
                        }
                        className="luma-slider w-full"
                        style={{
                          background: `linear-gradient(to right, ${accent.primary} ${(playbackSettings.crossfadeSec / 12) * 100}%, rgba(148,163,184,0.28) 0%)`,
                        }}
                      />
                    </div>

                    <div className="flex items-center justify-between px-5 py-4">
                      <div>
                        <p className="text-sm font-semibold">Reproducción sin pausas (Gapless)</p>
                        <p className="text-xs text-slate-500 dark:text-slate-400">
                          Transición continua en álbumes enlazados
                        </p>
                      </div>
                      <button
                        onClick={() =>
                          setPlaybackSettings((p) => ({ ...p, gapless: !p.gapless }))
                        }
                        className={`px-3.5 py-1.5 rounded-xl text-xs font-semibold cursor-pointer ${
                          playbackSettings.gapless
                            ? 'text-white'
                            : 'bg-slate-200 dark:bg-white/10 text-slate-600 dark:text-slate-300'
                        }`}
                        style={playbackSettings.gapless ? { backgroundColor: accent.primary } : undefined}
                      >
                        {playbackSettings.gapless ? 'Activo' : 'Inactivo'}
                      </button>
                    </div>

                    <div className="flex items-center justify-between px-5 py-4">
                      <div>
                        <p className="text-sm font-semibold">Reproducción en segundo plano</p>
                        <p className="text-xs text-slate-500 dark:text-slate-400">
                          Continuar audio al minimizar vídeos o cambiar de pantalla
                        </p>
                      </div>
                      <button
                        onClick={() => setBackgroundPlayback((v) => !v)}
                        className={`px-3.5 py-1.5 rounded-xl text-xs font-semibold cursor-pointer ${
                          backgroundPlayback
                            ? 'text-white'
                            : 'bg-slate-200 dark:bg-white/10 text-slate-600 dark:text-slate-300'
                        }`}
                        style={backgroundPlayback ? { backgroundColor: accent.primary } : undefined}
                      >
                        {backgroundPlayback ? 'Activo' : 'Inactivo'}
                      </button>
                    </div>

                    <div className="flex items-center justify-between px-5 py-4">
                      <div>
                        <p className="text-sm font-semibold">Comportamiento de la cola</p>
                        <p className="text-xs text-slate-500 dark:text-slate-400">
                          {playbackSettings.queueBehavior === 'replace'
                            ? 'Reemplazar cola con la lista activa'
                            : 'Insertar solo la pista elegida a continuación'}
                        </p>
                      </div>
                      <select
                        value={playbackSettings.queueBehavior}
                        onChange={(e) =>
                          setPlaybackSettings((p) => ({
                            ...p,
                            queueBehavior: e.target.value as 'replace' | 'next',
                          }))
                        }
                        className="px-3 py-1.5 rounded-xl text-xs font-medium bg-white/80 dark:bg-slate-900/80 border border-slate-200 dark:border-white/15"
                      >
                        <option value="replace">Lista completa</option>
                        <option value="next">Individual</option>
                      </select>
                    </div>

                    <button
                      onClick={() => setSleepDialogOpen(true)}
                      className="w-full flex items-center justify-between px-5 py-4 text-left cursor-pointer hover:bg-slate-900/[0.02] dark:hover:bg-white/[0.03]"
                    >
                      <div>
                        <p className="text-sm font-semibold">Temporizador de apagado</p>
                        <p className="text-xs text-slate-500 dark:text-slate-400 tabular-nums">
                          {sleepRemainingSec > 0
                            ? `Restante: ${formatTime(sleepRemainingSec)}`
                            : 'Desactivado'}
                        </p>
                      </div>
                      <ChevronRight className="w-4 h-4 text-slate-400" />
                    </button>
                  </div>
                </div>

                {/* 3. Biblioteca y Audio */}
                <div className="space-y-2">
                  <p className="text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400 px-1">
                    Biblioteca y Audio
                  </p>
                  <div
                    style={glassCardStyle}
                    className="luma-glass rounded-3xl border border-slate-200/80 dark:border-white/15 divide-y divide-slate-200/60 dark:divide-white/10"
                  >
                    <button
                      onClick={() => {
                        triggerHaptic(8);
                        setAppPermissionsDialogOpen(true);
                      }}
                      className="w-full flex items-center justify-between px-5 py-4 text-left cursor-pointer hover:bg-slate-900/[0.02] dark:hover:bg-white/[0.03]"
                    >
                      <div>
                        <p className="text-sm font-semibold">Permisos de biblioteca multimedia</p>
                        <p className="text-xs text-slate-500 dark:text-slate-400">
                          {audioPermGranted && videoPermGranted
                            ? 'Audio y vídeo concedidos'
                            : audioPermGranted || videoPermGranted
                            ? 'Acceso parcial concedido'
                            : 'Denegados · Pulsa para configurar'}
                        </p>
                      </div>
                      <ChevronRight className="w-4 h-4 text-slate-400" />
                    </button>

                    <button
                      onClick={() => {
                        triggerHaptic(8);
                        runAutoLibraryScan();
                      }}
                      className="w-full flex items-center justify-between px-5 py-4 text-left cursor-pointer hover:bg-slate-900/[0.02] dark:hover:bg-white/[0.03]"
                    >
                      <div>
                        <p className="text-sm font-semibold">Escanear biblioteca multimedia</p>
                        <p className="text-xs text-slate-500 dark:text-slate-400">
                          {isScanningLibrary
                            ? 'Escaneando archivos locales y etiquetas ID3…'
                            : `${tracks.length} canciones · ${videos.length} vídeos · Detección automática`}
                        </p>
                      </div>
                      <ChevronRight className="w-4 h-4 text-slate-400" />
                    </button>

                    <button
                      onClick={() => setDuplicatesDialogOpen(true)}
                      className="w-full flex items-center justify-between px-5 py-4 text-left cursor-pointer hover:bg-slate-900/[0.02] dark:hover:bg-white/[0.03]"
                    >
                      <div>
                        <p className="text-sm font-semibold">Detección de archivos duplicados</p>
                        <p className="text-xs text-slate-500 dark:text-slate-400">
                          {duplicateGroups.length} grupo(s) detectado(s)
                        </p>
                      </div>
                      <ChevronRight className="w-4 h-4 text-slate-400" />
                    </button>

                    <button
                      onClick={() => setSection('equalizer')}
                      className="w-full flex items-center justify-between px-5 py-4 text-left cursor-pointer hover:bg-slate-900/[0.02] dark:hover:bg-white/[0.03]"
                    >
                      <div>
                        <p className="text-sm font-semibold">Ecualizador y efectos 3D</p>
                        <p className="text-xs text-slate-500 dark:text-slate-400">
                          10 bandas · {eqConfig.preset}
                        </p>
                      </div>
                      <ChevronRight className="w-4 h-4 text-slate-400" />
                    </button>
                  </div>
                </div>

                {/* 4. General y Acerca de */}
                <div className="space-y-2">
                  <p className="text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400 px-1">
                    General y Acerca de
                  </p>
                  <div
                    style={glassCardStyle}
                    className="luma-glass rounded-3xl border border-slate-200/80 dark:border-white/15 divide-y divide-slate-200/60 dark:divide-white/10"
                  >
                    <div className="flex items-center justify-between px-5 py-4">
                      <div>
                        <p className="text-sm font-semibold">Notificaciones multimedia</p>
                        <p className="text-xs text-slate-500 dark:text-slate-400">
                          Controles en pantalla de bloqueo y auriculares Bluetooth en Android
                        </p>
                      </div>
                      <button
                        onClick={() => setNotificationsEnabled((v) => !v)}
                        className={`px-3.5 py-1.5 rounded-xl text-xs font-semibold cursor-pointer ${
                          notificationsEnabled
                            ? 'text-white'
                            : 'bg-slate-200 dark:bg-white/10 text-slate-600 dark:text-slate-300'
                        }`}
                        style={notificationsEnabled ? { backgroundColor: accent.primary } : undefined}
                      >
                        {notificationsEnabled ? 'Activo' : 'Inactivo'}
                      </button>
                    </div>

                    <div className="flex items-center justify-between px-5 py-4">
                      <p className="text-sm font-semibold">Idioma de la interfaz</p>
                      <span className="text-xs text-slate-500 dark:text-slate-300 font-medium">
                        Español
                      </span>
                    </div>

                    <button
                      onClick={() => setAboutDialogOpen(true)}
                      className="w-full flex items-center justify-between px-5 py-4 text-left cursor-pointer hover:bg-slate-900/[0.02] dark:hover:bg-white/[0.03]"
                    >
                      <div>
                        <p className="text-sm font-semibold">Acerca de Luma Player</p>
                        <p className="text-xs text-slate-500 dark:text-slate-400">
                          Ecosistema XanderAI · Proyecto nativo Android y APK
                        </p>
                      </div>
                      <Info className="w-4 h-4 text-slate-400" />
                    </button>
                  </div>
                </div>

                <div className="text-center pt-2">
                  <p className="text-xs text-slate-500 dark:text-slate-400">
                    Luma Player v1.0.0 · Hecho con ❤️ por XanderAI
                  </p>
                </div>
              </div>
            )}
          </section>

          {/* Columna derecha en escritorio: Reproductor expandido Liquid Glass */}
          <aside className="hidden lg:block lg:col-span-5 xl:col-span-4 sticky top-24">
            <div
              style={glassCardStyle}
              className="luma-glass-dock rounded-3xl p-6 border border-slate-200/80 dark:border-white/15 space-y-5"
            >
              <div className="flex items-center justify-between">
                <span className="text-xs font-semibold text-slate-500 dark:text-slate-300">
                  {showLyrics ? 'Letra sincronizada' : 'Reproductor activo'}
                </span>
                <div className="flex items-center gap-1.5">
                  <button
                    onClick={() => {
                      triggerHaptic(8);
                      setShowLyrics((v) => !v);
                    }}
                    className={`px-2.5 py-1 rounded-lg text-xs font-medium cursor-pointer ${
                      showLyrics
                        ? 'text-white'
                        : 'text-slate-600 dark:text-slate-300 hover:bg-slate-200/50 dark:hover:bg-white/10'
                    }`}
                    style={showLyrics ? { backgroundColor: accent.primary } : undefined}
                  >
                    Letra
                  </button>
                  <button
                    onClick={() => {
                      triggerHaptic(8);
                      const modes: VisualizerMode[] = ['spectrum', 'bars', 'waveform', 'circular', 'animated_waves'];
                      const next = modes[(modes.indexOf(visualizerMode) + 1) % modes.length];
                      setVisualizerMode(next);
                    }}
                    className="px-2.5 py-1 rounded-lg text-xs font-medium text-slate-600 dark:text-slate-300 hover:bg-slate-200/50 dark:hover:bg-white/10 cursor-pointer"
                  >
                    {visualizerLabels[visualizerMode]}
                  </button>
                </div>
              </div>

              {showLyrics ? (
                <div className="h-72 overflow-y-auto rounded-2xl p-4 bg-slate-900/5 dark:bg-black/25 space-y-3">
                  {currentTrack?.lyrics && currentTrack.lyrics.length > 0 ? (
                    currentTrack.lyrics.map((line, idx) => {
                      const nextLine = currentTrack.lyrics?.[idx + 1];
                      const active =
                        displayTime >= line.timeSec &&
                        (!nextLine || displayTime < nextLine.timeSec);
                      return (
                        <button
                          key={`${line.timeSec}-${idx}`}
                          onClick={() => seekTo(line.timeSec)}
                          className={`block w-full text-left transition-colors cursor-pointer ${
                            active
                              ? 'text-base font-bold text-slate-950 dark:text-white'
                              : 'text-sm text-slate-500 dark:text-slate-400'
                          }`}
                          style={active ? { color: accent.primary } : undefined}
                        >
                          {line.text}
                        </button>
                      );
                    })
                  ) : (
                    <p className="text-sm text-slate-500 dark:text-slate-400 text-center pt-20">
                      No hay letra incrustada ni archivo .lrc disponible para esta pista.
                    </p>
                  )}
                </div>
              ) : (
                <>
                  <div
                    key={`${currentTrack?.id ?? activeTitle}-${trackSlideDir}`}
                    onPointerDown={handleArtworkSwipeStart}
                    onPointerMove={handleArtworkSwipeMove}
                    onPointerUp={handleArtworkSwipeEnd}
                    onPointerCancel={() => {
                      pointerStartXRef.current = null;
                      setSwipeDragX(0);
                    }}
                    title="Desliza horizontalmente para cambiar de pista o toca para ampliar"
                    className={`relative aspect-square w-full max-w-[260px] mx-auto rounded-3xl overflow-hidden select-none touch-pan-y cursor-grab active:cursor-grabbing ${
                      effectiveArtworkAnim
                        ? trackSlideDir === 'prev'
                          ? 'luma-slide-prev'
                          : 'luma-slide-next'
                        : ''
                    }`}
                    style={{
                      transform: `translateX(${swipeDragX}px) rotate(${swipeDragX * 0.04}deg) scale(${
                        isPlaying && effectiveArtworkAnim ? 1.03 : 1
                      })`,
                      transition: swipeDragX === 0 ? 'transform 280ms cubic-bezier(0.16, 1, 0.3, 1)' : 'none',
                      boxShadow: effectiveLighting
                        ? `0 22px 48px -12px ${ambientColors?.primary ?? accent.primary}`
                        : undefined,
                    }}
                  >
                    <img
                      src={activeCover}
                      alt={activeTitle}
                      referrerPolicy="no-referrer"
                      draggable={false}
                      className="w-full h-full object-cover"
                    />
                  </div>

                  {effectiveVisualizer && (
                    <VisualizerCanvas
                      mode={visualizerMode}
                      isPlaying={isPlaying}
                      enabled={effectiveVisualizer}
                      accentPrimary={accent.primary}
                      accentSecondary={accent.secondary}
                      height={72}
                    />
                  )}
                </>
              )}

              <div
                key={`meta-${currentTrack?.id ?? activeTitle}`}
                className={`text-center space-y-1 ${
                  effectiveAnimations
                    ? trackSlideDir === 'prev'
                      ? 'luma-slide-prev'
                      : 'luma-slide-next'
                    : ''
                }`}
              >
                <h3 className="font-display text-lg font-bold text-slate-900 dark:text-white truncate">
                  {activeTitle}
                </h3>
                <p className="text-xs text-slate-500 dark:text-slate-400 truncate">
                  {activeSubtitle}
                </p>
              </div>

              <div className="space-y-1.5">
                <input
                  type="range"
                  min={0}
                  max={duration || 1}
                  step={0.2}
                  value={displayTime}
                  onChange={(e) => setSeekingTime(Number(e.target.value))}
                  onPointerUp={() => {
                    if (seekingTime !== null) {
                      seekTo(seekingTime);
                      setSeekingTime(null);
                    }
                  }}
                  onMouseUp={() => {
                    if (seekingTime !== null) {
                      seekTo(seekingTime);
                      setSeekingTime(null);
                    }
                  }}
                  onTouchEnd={() => {
                    if (seekingTime !== null) {
                      seekTo(seekingTime);
                      setSeekingTime(null);
                    }
                  }}
                  aria-label="Progreso de reproducción"
                  className="luma-slider w-full"
                  style={{
                    background: `linear-gradient(to right, ${accent.secondary} ${(displayTime / (duration || 1)) * 100}%, rgba(148,163,184,0.28) 0%)`,
                  }}
                />
                <div className="flex justify-between text-[11px] font-mono tabular-nums text-slate-500 dark:text-slate-400">
                  <span>{formatTime(displayTime)}</span>
                  <span>{formatTime(duration)}</span>
                </div>
              </div>

              <div className="flex items-center justify-between">
                <button
                  onClick={() => {
                    triggerHaptic(8);
                    setShuffle((v) => !v);
                  }}
                  aria-label="Aleatorio"
                  className="p-2 rounded-xl hover:bg-slate-200/60 dark:hover:bg-white/10 transition-transform active:scale-90 cursor-pointer"
                  style={shuffle ? { color: accent.primary } : undefined}
                >
                  <Shuffle className="w-4 h-4" />
                </button>
                <button
                  onClick={playPrev}
                  aria-label="Anterior"
                  className="p-2 text-slate-800 dark:text-white hover:opacity-80 transition-transform active:scale-90 cursor-pointer"
                >
                  <SkipBack className="w-5 h-5" />
                </button>
                <button
                  onClick={() => {
                    triggerHaptic(14);
                    togglePlayPause();
                  }}
                  aria-label={isPlaying ? 'Pausar' : 'Reproducir'}
                  className="w-14 h-14 rounded-full flex items-center justify-center text-white shadow-xl transition-transform active:scale-95 cursor-pointer"
                  style={{
                    background: `linear-gradient(135deg, ${accent.primary}, ${accent.secondary})`,
                    boxShadow:
                      isPlaying && effectiveLighting
                        ? `0 0 28px ${accent.primary}88`
                        : undefined,
                  }}
                >
                  {isPlaying ? <Pause className="w-6 h-6" /> : <Play className="w-6 h-6 ml-0.5" />}
                </button>
                <button
                  onClick={playNext}
                  aria-label="Siguiente"
                  className="p-2 text-slate-800 dark:text-white hover:opacity-80 transition-transform active:scale-90 cursor-pointer"
                >
                  <SkipForward className="w-5 h-5" />
                </button>
                <button
                  onClick={() => {
                    triggerHaptic(8);
                    setRepeat((r) => (r === 'off' ? 'all' : r === 'all' ? 'one' : 'off'));
                  }}
                  aria-label="Repetir"
                  className="p-2 rounded-xl hover:bg-slate-200/60 dark:hover:bg-white/10 transition-transform active:scale-90 cursor-pointer"
                  style={repeat !== 'off' ? { color: accent.primary } : undefined}
                >
                  {repeat === 'one' ? <Repeat1 className="w-4 h-4" /> : <Repeat className="w-4 h-4" />}
                </button>
              </div>

              <div className="flex items-center gap-3">
                <Volume2 className="w-4 h-4 text-slate-400 shrink-0" />
                <input
                  type="range"
                  min={0}
                  max={1}
                  step={0.02}
                  value={volume}
                  onChange={(e) => setVolume(Number(e.target.value))}
                  aria-label="Volumen"
                  className="luma-slider w-full"
                  style={{
                    background: `linear-gradient(to right, ${accent.primary} ${volume * 100}%, rgba(148,163,184,0.28) 0%)`,
                  }}
                />
              </div>

              <div className="grid grid-cols-4 gap-2 pt-1">
                <button
                  onClick={() => setSleepDialogOpen(true)}
                  aria-label="Temporizador"
                  className="h-11 rounded-2xl luma-glass-row bg-slate-900/5 dark:bg-white/[0.07] border border-slate-200/60 dark:border-white/10 flex items-center justify-center cursor-pointer active:scale-95 transition-transform"
                >
                  <Clock className="w-4 h-4" />
                </button>
                <button
                  onClick={() => {
                    if (currentTrack) {
                      triggerHaptic(14);
                      toggleFavorite(currentTrack.id);
                    }
                  }}
                  aria-label="Favorito"
                  className="h-11 rounded-2xl luma-glass-row bg-slate-900/5 dark:bg-white/[0.07] border border-slate-200/60 dark:border-white/10 flex items-center justify-center cursor-pointer active:scale-95 transition-transform"
                >
                  <Heart
                    key={`desk-fav-${isCurrentFavorite}`}
                    className={`w-4 h-4 ${
                      isCurrentFavorite ? 'text-pink-500 fill-pink-500 luma-heart-pop' : ''
                    }`}
                  />
                </button>
                <button
                  onClick={() => {
                    triggerHaptic(8);
                    setSection('queue');
                  }}
                  aria-label="Cola"
                  className="h-11 rounded-2xl luma-glass-row bg-slate-900/5 dark:bg-white/[0.07] border border-slate-200/60 dark:border-white/10 flex items-center justify-center cursor-pointer active:scale-95 transition-transform"
                >
                  <ListMusic className="w-4 h-4" />
                </button>
                <button
                  onClick={() => {
                    triggerHaptic(8);
                    setSection('equalizer');
                  }}
                  aria-label="Ecualizador"
                  className="h-11 rounded-2xl luma-glass-row bg-slate-900/5 dark:bg-white/[0.07] border border-slate-200/60 dark:border-white/10 flex items-center justify-center cursor-pointer active:scale-95 transition-transform"
                >
                  <SlidersHorizontal className="w-4 h-4" />
                </button>
              </div>
            </div>
          </aside>
        </div>
      </main>

      {/* Mini reproductor persistente (con deslizar hacia arriba) y barra inferior en móvil */}
      <div className="lg:hidden fixed bottom-0 inset-x-0 z-40 px-3 pb-2 space-y-1.5 pointer-events-none">
        <div
          style={glassCardStyle}
          onPointerDown={(e) => {
            miniStartYRef.current = e.clientY;
          }}
          onPointerUp={(e) => {
            if (miniStartYRef.current !== null && e.clientY - miniStartYRef.current < -36) {
              triggerHaptic(12);
              if (activeVideo && videoMinimized) setVideoMinimized(false);
              else setMobilePlayerOpen(true);
            }
            miniStartYRef.current = null;
          }}
          className="pointer-events-auto luma-glass-dock rounded-2xl overflow-hidden border border-slate-200/80 dark:border-white/15 shadow-lg touch-pan-x"
        >
          <div className="px-3 py-2 flex items-center gap-3">
            <button
              onClick={() => {
                triggerHaptic(8);
                if (activeVideo && videoMinimized) setVideoMinimized(false);
                else setMobilePlayerOpen(true);
              }}
              className="flex items-center gap-3 flex-1 min-w-0 text-left cursor-pointer"
            >
              <img
                src={activeCover}
                alt={activeTitle}
                referrerPolicy="no-referrer"
                className="w-10 h-10 rounded-xl object-cover shrink-0"
              />
              <div className="min-w-0">
                <p className="text-xs font-semibold text-slate-900 dark:text-white truncate">
                  {activeTitle}
                </p>
                <p className="text-[11px] text-slate-500 dark:text-slate-400 truncate">
                  {activeSubtitle}
                </p>
              </div>
            </button>
            <button
              onClick={() => {
                triggerHaptic(12);
                togglePlayPause();
              }}
              aria-label={isPlaying ? 'Pausar' : 'Reproducir'}
              className="w-9 h-9 rounded-xl flex items-center justify-center text-white shrink-0 cursor-pointer active:scale-95 transition-transform"
              style={{ backgroundColor: accent.primary }}
            >
              {isPlaying ? <Pause className="w-4 h-4" /> : <Play className="w-4 h-4 ml-0.5" />}
            </button>
            <button
              onClick={playNext}
              aria-label="Siguiente"
              className="p-2 text-slate-700 dark:text-slate-200 cursor-pointer active:scale-90 transition-transform"
            >
              <SkipForward className="w-4 h-4" />
            </button>
          </div>
          <div className="h-[2.5px] w-full bg-slate-300/40 dark:bg-white/10">
            <div
              className="h-full transition-all duration-200"
              style={{
                width: `${Math.min(100, (displayTime / (duration || 1)) * 100)}%`,
                background: `linear-gradient(to right, ${accent.primary}, ${accent.secondary})`,
              }}
            />
          </div>
        </div>

        <nav
          style={glassCardStyle}
          className="relative pointer-events-auto luma-glass-dock rounded-2xl border border-slate-200/80 dark:border-white/15 shadow-xl grid grid-cols-5 p-1"
        >
          {(() => {
            const activeIdx = Math.max(0, navItems.findIndex((i) => i.id === section));
            return (
              <div
                aria-hidden="true"
                className="absolute top-1 bottom-1 left-1 rounded-xl transition-transform duration-300 ease-out pointer-events-none"
                style={{
                  width: 'calc((100% - 8px) / 5)',
                  transform: `translateX(${activeIdx * 100}%)`,
                  background: `linear-gradient(180deg, ${accent.secondary}33, ${accent.primary}22)`,
                  border: '1px solid rgba(255,255,255,0.28)',
                }}
              />
            );
          })()}
          {navItems.map((item) => {
            const Icon = item.icon;
            const active = section === item.id;
            return (
              <button
                key={item.id}
                onClick={() => {
                  triggerHaptic(8);
                  if (item.id === 'playlists') setSelectedPlaylistId(null);
                  setSection(item.id);
                }}
                className="relative z-10 flex flex-col items-center justify-center gap-0.5 py-1.5 cursor-pointer"
                style={active ? { color: accent.primary } : undefined}
              >
                <Icon className={`w-5 h-5 transition-transform ${active ? 'scale-110' : ''}`} />
                <span className="text-[10px] font-medium">{item.label}</span>
              </button>
            );
          })}
        </nav>
      </div>

      {/* Reproductor expandido móvil */}
      {mobilePlayerOpen && (
        <div className="lg:hidden fixed inset-0 z-50 bg-slate-50/95 dark:bg-[#050C1F]/95 backdrop-blur-2xl flex flex-col p-5 overflow-y-auto luma-section-in">
          <div className="flex items-center justify-between mb-4">
            <button
              onClick={() => setMobilePlayerOpen(false)}
              aria-label="Minimizar reproductor"
              className="p-2 rounded-xl hover:bg-slate-200/50 dark:hover:bg-white/10 cursor-pointer"
            >
              <ChevronDown className="w-6 h-6" />
            </button>
            <span className="text-xs font-semibold text-slate-500 dark:text-slate-300">
              {showLyrics ? 'Letra de la canción' : 'Reproduciendo ahora'}
            </span>
            <div className="flex items-center gap-2">
              <button
                onClick={() => {
                  const modes: VisualizerMode[] = ['spectrum', 'bars', 'waveform', 'circular', 'animated_waves'];
                  const next = modes[(modes.indexOf(visualizerMode) + 1) % modes.length];
                  setVisualizerMode(next);
                }}
                className="text-[11px] font-medium px-2 py-1 rounded-lg bg-slate-900/5 dark:bg-white/10 cursor-pointer"
              >
                {visualizerLabels[visualizerMode]}
              </button>
              <button
                onClick={() => setShowLyrics((v) => !v)}
                className="text-xs font-semibold cursor-pointer"
                style={{ color: accent.primary }}
              >
                {showLyrics ? 'Portada' : 'Letra'}
              </button>
            </div>
          </div>

          <div className="flex-1 flex flex-col justify-center gap-5 max-w-md mx-auto w-full">
            {showLyrics ? (
              <div className="h-64 overflow-y-auto rounded-3xl p-4 bg-slate-900/5 dark:bg-white/[0.05] space-y-3">
                {currentTrack?.lyrics && currentTrack.lyrics.length > 0 ? (
                  currentTrack.lyrics.map((line, idx) => (
                    <p key={`${line.timeSec}-${idx}`} className="text-sm text-slate-700 dark:text-slate-200">
                      {line.text}
                    </p>
                  ))
                ) : (
                  <p className="text-sm text-slate-500 text-center pt-20">
                    Sin letra disponible para esta pista.
                  </p>
                )}
              </div>
            ) : (
              <div
                key={`mob-${currentTrack?.id ?? activeTitle}-${trackSlideDir}`}
                onPointerDown={handleArtworkSwipeStart}
                onPointerMove={handleArtworkSwipeMove}
                onPointerUp={handleArtworkSwipeEnd}
                onPointerCancel={() => {
                  pointerStartXRef.current = null;
                  setSwipeDragX(0);
                }}
                className={`w-64 h-64 mx-auto rounded-3xl overflow-hidden select-none touch-pan-y ${
                  effectiveArtworkAnim
                    ? trackSlideDir === 'prev'
                      ? 'luma-slide-prev'
                      : 'luma-slide-next'
                    : ''
                }`}
                style={{
                  transform: `translateX(${swipeDragX}px) rotate(${swipeDragX * 0.04}deg) scale(${
                    isPlaying && effectiveArtworkAnim ? 1.03 : 1
                  })`,
                  transition: swipeDragX === 0 ? 'transform 280ms cubic-bezier(0.16, 1, 0.3, 1)' : 'none',
                  boxShadow: effectiveLighting
                    ? `0 22px 48px -12px ${ambientColors?.primary ?? accent.primary}`
                    : undefined,
                }}
              >
                <img
                  src={activeCover}
                  alt={activeTitle}
                  referrerPolicy="no-referrer"
                  draggable={false}
                  className="w-full h-full object-cover"
                />
              </div>
            )}

            {effectiveVisualizer && (
              <VisualizerCanvas
                mode={visualizerMode}
                isPlaying={isPlaying}
                enabled={effectiveVisualizer}
                accentPrimary={accent.primary}
                accentSecondary={accent.secondary}
                height={68}
              />
            )}
            <div className="text-center">
              <h3 className="font-display text-xl font-bold text-slate-900 dark:text-white truncate">
                {activeTitle}
              </h3>
              <p className="text-sm text-slate-500 dark:text-slate-400">{activeSubtitle}</p>
            </div>
            <div>
              <input
                type="range"
                min={0}
                max={duration || 1}
                step={0.2}
                value={displayTime}
                onChange={(e) => setSeekingTime(Number(e.target.value))}
                onPointerUp={() => {
                  if (seekingTime !== null) {
                    seekTo(seekingTime);
                    setSeekingTime(null);
                  }
                }}
                onTouchEnd={() => {
                  if (seekingTime !== null) {
                    seekTo(seekingTime);
                    setSeekingTime(null);
                  }
                }}
                className="luma-slider w-full"
                style={{
                  background: `linear-gradient(to right, ${accent.secondary} ${(displayTime / (duration || 1)) * 100}%, rgba(148,163,184,0.28) 0%)`,
                }}
              />
              <div className="flex justify-between text-xs font-mono tabular-nums text-slate-500 dark:text-slate-400 mt-1">
                <span>{formatTime(displayTime)}</span>
                <span>{formatTime(duration)}</span>
              </div>
            </div>
            <div className="flex items-center justify-between px-2">
              <button
                onClick={() => {
                  triggerHaptic(8);
                  setShuffle((v) => !v);
                }}
                aria-label="Aleatorio"
              >
                <Shuffle className="w-5 h-5" style={shuffle ? { color: accent.primary } : undefined} />
              </button>
              <button onClick={playPrev} aria-label="Anterior">
                <SkipBack className="w-6 h-6" />
              </button>
              <button
                onClick={() => {
                  triggerHaptic(14);
                  togglePlayPause();
                }}
                className="w-16 h-16 rounded-full flex items-center justify-center text-white shadow-xl active:scale-95 transition-transform"
                style={{ background: `linear-gradient(135deg, ${accent.primary}, ${accent.secondary})` }}
              >
                {isPlaying ? <Pause className="w-7 h-7" /> : <Play className="w-7 h-7 ml-0.5" />}
              </button>
              <button onClick={playNext} aria-label="Siguiente">
                <SkipForward className="w-6 h-6" />
              </button>
              <button
                onClick={() => {
                  triggerHaptic(8);
                  setRepeat((r) => (r === 'off' ? 'all' : r === 'all' ? 'one' : 'off'));
                }}
                aria-label="Repetir"
              >
                {repeat === 'one' ? (
                  <Repeat1 className="w-5 h-5" style={{ color: accent.primary }} />
                ) : (
                  <Repeat className="w-5 h-5" style={repeat !== 'off' ? { color: accent.primary } : undefined} />
                )}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Modal: Portada ampliada */}
      {coverModalOpen && (
        <div
          onClick={() => setCoverModalOpen(false)}
          className="fixed inset-0 z-50 bg-black/80 backdrop-blur-xl flex items-center justify-center p-6 luma-section-in cursor-pointer"
        >
          <div
            onClick={(e) => e.stopPropagation()}
            className="w-full max-w-md space-y-4 text-center cursor-default"
          >
            <div className="flex justify-end">
              <button
                onClick={() => setCoverModalOpen(false)}
                aria-label="Cerrar portada ampliada"
                className="p-2 rounded-full bg-white/15 text-white hover:bg-white/25 cursor-pointer"
              >
                <X className="w-5 h-5" />
              </button>
            </div>
            <img
              src={activeCover}
              alt={activeTitle}
              referrerPolicy="no-referrer"
              className="w-full aspect-square rounded-3xl object-cover shadow-2xl border border-white/20"
            />
            <div>
              <p className="font-display text-xl font-bold text-white truncate">{activeTitle}</p>
              <p className="text-sm text-slate-300 truncate">{activeSubtitle}</p>
            </div>
          </div>
        </div>
      )}

      {/* Modal: Añadir a playlist */}
      {playlistPickerTrackId && (
        <div className="fixed inset-0 z-50 bg-black/50 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="w-full max-w-sm luma-glass rounded-3xl p-5 bg-white dark:bg-[#0B1733] border border-slate-200 dark:border-white/15 space-y-4 shadow-2xl">
            <div className="flex items-center justify-between">
              <h3 className="font-display text-base font-bold">Añadir a playlist</h3>
              <button onClick={() => setPlaylistPickerTrackId(null)} className="cursor-pointer">
                <X className="w-4 h-4" />
              </button>
            </div>
            <div className="space-y-2">
              {playlists.map((pl) => (
                <button
                  key={pl.id}
                  onClick={() => {
                    setPlaylists((prev) =>
                      prev.map((p) =>
                        p.id === pl.id && !p.trackIds.includes(playlistPickerTrackId)
                          ? { ...p, trackIds: [...p.trackIds, playlistPickerTrackId] }
                          : p
                      )
                    );
                    setPlaylistPickerTrackId(null);
                  }}
                  className="w-full flex items-center justify-between px-4 py-2.5 rounded-xl bg-slate-100 dark:bg-white/[0.06] hover:bg-sky-500/15 text-sm font-medium cursor-pointer"
                >
                  <span>{pl.name}</span>
                  <span className="text-xs text-slate-500 tabular-nums">{pl.trackIds.length}</span>
                </button>
              ))}
            </div>
          </div>
        </div>
      )}

      {/* Modal: Editar metadatos */}
      {editingTrack && (
        <div className="fixed inset-0 z-50 bg-black/50 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="w-full max-w-sm luma-glass rounded-3xl p-5 bg-white dark:bg-[#0B1733] border border-slate-200 dark:border-white/15 space-y-4 shadow-2xl">
            <div className="flex items-center justify-between">
              <h3 className="font-display text-base font-bold">Editar metadatos</h3>
              <button onClick={() => setEditingTrack(null)} className="cursor-pointer">
                <X className="w-4 h-4" />
              </button>
            </div>
            <div className="space-y-3 text-xs">
              <div>
                <label className="block text-slate-500 mb-1">Título</label>
                <input
                  value={editTitle}
                  onChange={(e) => setEditTitle(e.target.value)}
                  className="w-full px-3 py-2 rounded-xl bg-slate-100 dark:bg-white/10 border border-slate-200 dark:border-white/15 text-sm"
                />
              </div>
              <div>
                <label className="block text-slate-500 mb-1">Artista</label>
                <input
                  value={editArtist}
                  onChange={(e) => setEditArtist(e.target.value)}
                  className="w-full px-3 py-2 rounded-xl bg-slate-100 dark:bg-white/10 border border-slate-200 dark:border-white/15 text-sm"
                />
              </div>
              <div>
                <label className="block text-slate-500 mb-1">Álbum</label>
                <input
                  value={editAlbum}
                  onChange={(e) => setEditAlbum(e.target.value)}
                  className="w-full px-3 py-2 rounded-xl bg-slate-100 dark:bg-white/10 border border-slate-200 dark:border-white/15 text-sm"
                />
              </div>
            </div>
            <div className="flex justify-end gap-2 pt-1">
              <button
                onClick={() => setEditingTrack(null)}
                className="px-3.5 py-2 rounded-xl text-xs font-medium text-slate-500 cursor-pointer"
              >
                Cancelar
              </button>
              <button
                onClick={() => {
                  setTracks((prev) =>
                    prev.map((t) =>
                      t.id === editingTrack.id
                        ? {
                            ...t,
                            title: editTitle.trim() || t.title,
                            artist: editArtist.trim() || t.artist,
                            album: editAlbum.trim() || t.album,
                          }
                        : t
                    )
                  );
                  setEditingTrack(null);
                  showNotice('Metadatos actualizados.');
                }}
                className="px-4 py-2 rounded-xl text-xs font-semibold text-white cursor-pointer"
                style={{ backgroundColor: accent.primary }}
              >
                Guardar
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Modal: Información del archivo */}
      {infoTrack && (
        <div className="fixed inset-0 z-50 bg-black/50 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="w-full max-w-sm luma-glass rounded-3xl p-5 bg-white dark:bg-[#0B1733] border border-slate-200 dark:border-white/15 space-y-3 shadow-2xl text-sm">
            <div className="flex items-center justify-between">
              <h3 className="font-display text-base font-bold">Información del archivo</h3>
              <button onClick={() => setInfoTrack(null)} className="cursor-pointer">
                <X className="w-4 h-4" />
              </button>
            </div>
            <div className="space-y-1.5 text-xs text-slate-600 dark:text-slate-300">
              <p><strong>Título:</strong> {infoTrack.title}</p>
              <p><strong>Artista:</strong> {infoTrack.artist}</p>
              <p><strong>Álbum:</strong> {infoTrack.album}</p>
              <p><strong>Duración:</strong> {formatTime(infoTrack.durationSec)}</p>
              <p><strong>Formato:</strong> {infoTrack.mimeType ?? 'Audio integrado'}</p>
              {infoTrack.fileSizeBytes && (
                <p><strong>Tamaño:</strong> {(infoTrack.fileSizeBytes / (1024 * 1024)).toFixed(2)} MB</p>
              )}
              {infoTrack.filePathLabel && (
                <p><strong>Archivo:</strong> {infoTrack.filePathLabel}</p>
              )}
            </div>
            <div className="flex justify-end pt-1">
              <button
                onClick={() => setInfoTrack(null)}
                className="px-4 py-2 rounded-xl text-xs font-semibold text-white cursor-pointer"
                style={{ backgroundColor: accent.primary }}
              >
                Cerrar
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Modal: Renombrar playlist */}
      {renamingPlaylist && (
        <div className="fixed inset-0 z-50 bg-black/50 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="w-full max-w-sm luma-glass rounded-3xl p-5 bg-white dark:bg-[#0B1733] border border-slate-200 dark:border-white/15 space-y-4 shadow-2xl">
            <h3 className="font-display text-base font-bold">Renombrar playlist</h3>
            <input
              value={renameText}
              onChange={(e) => setRenameText(e.target.value)}
              className="w-full px-3 py-2 rounded-xl bg-slate-100 dark:bg-white/10 border border-slate-200 dark:border-white/15 text-sm"
            />
            <div className="flex justify-end gap-2">
              <button
                onClick={() => setRenamingPlaylist(null)}
                className="px-3 py-2 text-xs text-slate-500 cursor-pointer"
              >
                Cancelar
              </button>
              <button
                onClick={() => {
                  if (renameText.trim()) {
                    setPlaylists((prev) =>
                      prev.map((p) =>
                        p.id === renamingPlaylist.id ? { ...p, name: renameText.trim() } : p
                      )
                    );
                  }
                  setRenamingPlaylist(null);
                }}
                className="px-4 py-2 rounded-xl text-xs font-semibold text-white cursor-pointer"
                style={{ backgroundColor: accent.primary }}
              >
                Guardar
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Modal: Duplicados */}
      {duplicatesDialogOpen && (
        <div className="fixed inset-0 z-50 bg-black/50 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="w-full max-w-sm luma-glass rounded-3xl p-5 bg-white dark:bg-[#0B1733] border border-slate-200 dark:border-white/15 space-y-4 shadow-2xl">
            <div className="flex items-center justify-between">
              <h3 className="font-display text-base font-bold">Archivos duplicados</h3>
              <button onClick={() => setDuplicatesDialogOpen(false)} className="cursor-pointer">
                <X className="w-4 h-4" />
              </button>
            </div>
            {duplicateGroups.length === 0 ? (
              <p className="text-xs text-slate-500 dark:text-slate-300">
                No se detectaron pistas duplicadas en la biblioteca actual.
              </p>
            ) : (
              <div className="space-y-2 max-h-60 overflow-y-auto text-xs">
                {duplicateGroups.map((grp, i) => (
                  <div key={i} className="p-2.5 rounded-xl bg-slate-100 dark:bg-white/5">
                    <p className="font-semibold">
                      {grp[0].title} — {grp[0].artist}
                    </p>
                    <p className="text-slate-500">{grp.length} copias detectadas</p>
                  </div>
                ))}
              </div>
            )}
            <div className="flex justify-end">
              <button
                onClick={() => setDuplicatesDialogOpen(false)}
                className="px-4 py-2 rounded-xl text-xs font-semibold text-white cursor-pointer"
                style={{ backgroundColor: accent.primary }}
              >
                Cerrar
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Modal: Temporizador */}
      {sleepDialogOpen && (
        <div className="fixed inset-0 z-50 bg-black/50 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="w-full max-w-sm luma-glass rounded-3xl p-5 bg-white dark:bg-[#0B1733] border border-slate-200 dark:border-white/15 space-y-4 shadow-2xl">
            <div className="flex items-center justify-between">
              <h3 className="font-display text-base font-bold">Temporizador de apagado</h3>
              <button onClick={() => setSleepDialogOpen(false)} className="cursor-pointer">
                <X className="w-4 h-4" />
              </button>
            </div>
            <div className="grid grid-cols-3 gap-2">
              {[10, 15, 30, 45, 60].map((mins) => (
                <button
                  key={mins}
                  onClick={() => {
                    setSleepRemainingSec(mins * 60);
                    setSleepDialogOpen(false);
                  }}
                  className="py-2.5 rounded-xl bg-slate-100 dark:bg-white/[0.07] hover:bg-sky-500/20 text-xs font-semibold tabular-nums cursor-pointer"
                >
                  {mins} min
                </button>
              ))}
              <button
                onClick={() => {
                  setSleepRemainingSec(0);
                  setSleepDialogOpen(false);
                }}
                className="py-2.5 rounded-xl bg-rose-500/15 text-rose-500 text-xs font-semibold cursor-pointer"
              >
                Apagar
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Modal: Acerca de */}
      {aboutDialogOpen && (
        <div className="fixed inset-0 z-50 bg-black/50 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="w-full max-w-md luma-glass rounded-3xl p-6 bg-white dark:bg-[#0B1733] border border-slate-200 dark:border-white/15 space-y-3 shadow-2xl">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2.5">
                <Disc3 className="w-5 h-5" style={{ color: accent.primary }} />
                <h3 className="font-display text-lg font-bold">Luma Player</h3>
              </div>
              <button onClick={() => setAboutDialogOpen(false)} className="cursor-pointer">
                <X className="w-4 h-4" />
              </button>
            </div>
            <p className="text-sm text-slate-600 dark:text-slate-300 leading-relaxed">
              Reproductor multimedia personal local-first diseñado con estética Liquid Glass para el ecosistema XanderAI.
            </p>
            <p className="text-xs text-slate-500 dark:text-slate-400 leading-relaxed">
              El código fuente nativo de Android (Kotlin, Jetpack Compose, Media3/ExoPlayer, Room, MediaStore, caché ID3 local, Equalizer y AppWidget) se encuentra en <code className="font-mono">android/</code> junto con el flujo de compilación automática de APK en <code className="font-mono">.github/workflows/build-apk.yml</code>.
            </p>
            <div className="pt-2 flex justify-end">
              <button
                onClick={() => setAboutDialogOpen(false)}
                className="px-4 py-2 rounded-xl text-xs font-semibold text-white cursor-pointer"
                style={{ backgroundColor: accent.primary }}
              >
                Cerrar
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Modal: Solicitud inicial de permisos multimedia */}
      {permissionPromptOpen && (
        <div className="fixed inset-0 z-50 bg-black/55 backdrop-blur-md flex items-center justify-center p-4">
          <div className="w-full max-w-md luma-glass-modal rounded-3xl p-6 bg-white/95 dark:bg-[#0B1733]/95 border border-slate-200 dark:border-white/20 space-y-4 shadow-2xl">
            <div className="flex items-center gap-3">
              <div
                className="w-12 h-12 rounded-2xl flex items-center justify-center shrink-0"
                style={{ background: `linear-gradient(135deg, ${accent.primary}33, ${accent.secondary}33)` }}
              >
                <FolderOpen className="w-6 h-6" style={{ color: accent.secondary }} />
              </div>
              <div>
                <h3 className="font-display text-lg font-bold text-slate-900 dark:text-white">
                  Permitir acceso multimedia
                </h3>
                <p className="text-xs text-slate-500 dark:text-slate-400">
                  Detección automática sin conexión
                </p>
              </div>
            </div>
            <p className="text-sm text-slate-600 dark:text-slate-300 leading-relaxed">
              ¿Permitir que <strong className="font-semibold text-slate-900 dark:text-white">Luma Player</strong> acceda a los archivos de audio (MP3, FLAC, AAC, WAV) y vídeo (MP4, MKV, WebM) de tu dispositivo para escanear tu biblioteca automáticamente?
            </p>
            <div className="flex flex-col sm:flex-row gap-2.5 pt-1">
              <button
                onClick={() => {
                  triggerHaptic(14);
                  grantAllMediaPermissions();
                }}
                className="flex-1 py-3 px-4 rounded-2xl text-sm font-semibold text-white shadow-lg cursor-pointer"
                style={{ background: `linear-gradient(135deg, ${accent.primary}, ${accent.secondary})` }}
              >
                Permitir acceso
              </button>
              <button
                onClick={() => {
                  triggerHaptic(8);
                  denyMediaPermissions();
                }}
                className="flex-1 py-3 px-4 rounded-2xl text-sm font-semibold bg-slate-100 dark:bg-white/[0.08] text-slate-700 dark:text-slate-200 border border-slate-200 dark:border-white/15 cursor-pointer"
              >
                No permitir
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Modal: Ajustes de permisos de la aplicación */}
      {appPermissionsDialogOpen && (
        <div className="fixed inset-0 z-50 bg-black/55 backdrop-blur-md flex items-center justify-center p-4">
          <div className="w-full max-w-md luma-glass-modal rounded-3xl p-6 bg-white/95 dark:bg-[#0B1733]/95 border border-slate-200 dark:border-white/20 space-y-4 shadow-2xl">
            <div className="flex items-center justify-between">
              <h3 className="font-display text-lg font-bold text-slate-900 dark:text-white">
                Permisos de la aplicación
              </h3>
              <button onClick={() => setAppPermissionsDialogOpen(false)} className="cursor-pointer">
                <X className="w-4 h-4" />
              </button>
            </div>
            <p className="text-xs text-slate-500 dark:text-slate-400 leading-relaxed">
              Activa los permisos multimedia de Luma Player. Al conceder acceso, la biblioteca se escaneará automáticamente.
            </p>
            <div className="space-y-3">
              <div className="flex items-center justify-between p-3.5 rounded-2xl bg-slate-100/80 dark:bg-white/[0.06] border border-slate-200/70 dark:border-white/10">
                <div>
                  <p className="text-sm font-semibold text-slate-900 dark:text-white">Música y audio</p>
                  <p className="text-xs text-slate-500 dark:text-slate-400">MP3, FLAC, AAC, WAV, OGG</p>
                </div>
                <input
                  type="checkbox"
                  checked={audioPermGranted}
                  onChange={(e) => {
                    const next = e.target.checked;
                    setMediaPermissionPrompted(true);
                    setAudioPermGranted(next);
                    if (next) runAutoLibraryScan(true, videoPermGranted);
                  }}
                  className="w-5 h-5 accent-sky-500 cursor-pointer"
                />
              </div>
              <div className="flex items-center justify-between p-3.5 rounded-2xl bg-slate-100/80 dark:bg-white/[0.06] border border-slate-200/70 dark:border-white/10">
                <div>
                  <p className="text-sm font-semibold text-slate-900 dark:text-white">Fotos y vídeos</p>
                  <p className="text-xs text-slate-500 dark:text-slate-400">MP4, MKV, WebM, MOV</p>
                </div>
                <input
                  type="checkbox"
                  checked={videoPermGranted}
                  onChange={(e) => {
                    const next = e.target.checked;
                    setMediaPermissionPrompted(true);
                    setVideoPermGranted(next);
                    if (next) runAutoLibraryScan(audioPermGranted, true);
                  }}
                  className="w-5 h-5 accent-sky-500 cursor-pointer"
                />
              </div>
            </div>
            <div className="flex justify-end pt-1">
              <button
                onClick={() => setAppPermissionsDialogOpen(false)}
                className="px-4 py-2 rounded-xl text-xs font-semibold text-white cursor-pointer"
                style={{ backgroundColor: accent.primary }}
              >
                Listo
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
