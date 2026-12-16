export type NavSection =
  | 'home'
  | 'music'
  | 'videos'
  | 'playlists'
  | 'queue'
  | 'equalizer'
  | 'settings';

export type VisualizerMode = 'spectrum' | 'bars' | 'waveform' | 'circular' | 'animated_waves';
export type MotionIntensity = 'full' | 'balanced' | 'minimal';
export type GestureSensitivity = 'low' | 'medium' | 'high';
export type RepeatMode = 'off' | 'all' | 'one';
export type ThemeMode = 'dark' | 'light' | 'auto';
export type SortKey = 'recent' | 'title' | 'artist' | 'album' | 'duration';
export type DurationFilter = 'all' | 'short' | 'medium' | 'long';
export type QueueBehavior = 'replace' | 'next';

export interface AccentOption {
  id: string;
  label: string;
  primary: string;
  secondary: string;
}

export interface LyricLine {
  timeSec: number;
  text: string;
}

export interface TrackItem {
  id: string;
  title: string;
  artist: string;
  album: string;
  durationSec: number;
  coverUrl: string;
  sourceType: 'synth' | 'file';
  fileUrl?: string;
  synthSeed?: number;
  lyrics?: LyricLine[];
  addedAt: number;
  fileSizeBytes?: number;
  mimeType?: string;
  filePathLabel?: string;
}

export interface VideoMediaItem {
  id: string;
  title: string;
  folder: string;
  durationSec: number;
  resolution: string;
  sizeLabel: string;
  posterUrl: string;
  sourceType: 'generated' | 'file';
  fileUrl?: string;
}

export interface PlaylistItem {
  id: string;
  name: string;
  accentGradient: string;
  trackIds: string[];
}

export interface EqualizerConfig {
  enabled: boolean;
  preset: string;
  bandsDb: number[]; // 10 bands: -12..+12 dB
  bassBoost: number; // 0..100
  effect3D: number; // 0..100
}

export interface AppearanceSettings {
  customBgDataUrl: string | null;
  bgBlur: number; // 0..1
  bgDim: number; // 0.05..0.85
  bgBrightness: number; // 0.45..1.3
  cardOpacity: number; // 0.2..1
  glassBlur: number; // 0..1
  animationsEnabled: boolean;
  motionIntensity: MotionIntensity;
  reducedMotion: boolean;
  batterySaver: boolean;
  hapticsEnabled: boolean;
  artworkAnimation: boolean;
  dynamicBackground: boolean;
  lightingEffects: boolean;
  visualizerEnabled: boolean;
  gestureSensitivity: GestureSensitivity;
}

export interface PlaybackSettings {
  crossfadeSec: number; // 0..12
  gapless: boolean;
  resumeOnStart: boolean;
  queueBehavior: QueueBehavior;
  autoScanOnStart: boolean;
}
