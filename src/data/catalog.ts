import { AccentOption, PlaylistItem, TrackItem, VideoMediaItem } from '../types';

export const ACCENT_OPTIONS: AccentOption[] = [
  { id: 'sky', label: 'Azul Luma', primary: '#3FA9FF', secondary: '#7CE8FF' },
  { id: 'indigo', label: 'Índigo', primary: '#5D7CFF', secondary: '#9FB4FF' },
  { id: 'violet', label: 'Violeta', primary: '#9E6BFF', secondary: '#C7A6FF' },
  { id: 'rose', label: 'Rosa', primary: '#FF5E9E', secondary: '#FFA8CB' },
  { id: 'amber', label: 'Ámbar', primary: '#FFA43D', secondary: '#FFD089' },
  { id: 'emerald', label: 'Esmeralda', primary: '#34D399', secondary: '#86EFAC' },
  { id: 'silver', label: 'Platino', primary: '#9DB4D4', secondary: '#E2ECF9' },
];

export const EQ_FREQUENCIES = ['60', '170', '310', '600', '1k', '3k', '6k', '12k', '14k', '16k'];

export const EQ_PRESETS: Record<string, number[]> = {
  Normal: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
  Pop: [-1.5, 1.5, 3.5, 4.5, 3, -1, -1.5, 1, 2.5, 3],
  Rock: [5, 3.5, 1.5, -1.5, -2.5, 1, 3.5, 5, 5.5, 5],
  Jazz: [3.5, 2.5, 1, 2, -2, -1.5, 1, 2.5, 3.5, 4],
  'Clásico': [4.5, 3.5, 2, 1, -1, -0.5, 2, 3.5, 4, 4.5],
  'Electrónica': [6, 4.5, 1.5, 0, -2, 2, 3.5, 5.5, 6.5, 6],
  Personalizado: [1, 2.5, 4.5, 3, 1.5, 2.5, 4, 5.5, 4.5, 3.5],
};

export const INITIAL_TRACKS: TrackItem[] = [
  {
    id: 'night-dreams',
    title: 'Night Dreams',
    artist: 'XanderAI',
    album: 'Luma Sessions Vol. I',
    durationSec: 204,
    coverUrl: '/src/assets/images/cover_night_dreams_1797436872645.jpg',
    sourceType: 'synth',
    synthSeed: 0,
    addedAt: 1734300000,
    lyrics: [
      { timeSec: 0, text: 'Luces sobre el océano en calma' },
      { timeSec: 8, text: 'Reflejos de cristal bajo la luna llena' },
      { timeSec: 16, text: 'Cada frecuencia despierta en la oscuridad' },
      { timeSec: 24, text: 'Respiramos el pulso de Night Dreams' },
      { timeSec: 34, text: 'Ondas azules cruzando el horizonte' },
      { timeSec: 44, text: 'Silencio líquido, sonido infinito' },
    ],
  },
  {
    id: 'skyborn',
    title: 'Skyborn',
    artist: 'Dreamer',
    album: 'Aurora Horizons',
    durationSec: 197,
    coverUrl: '/src/assets/images/cover_skyborn_1797436874640.jpg',
    sourceType: 'synth',
    synthSeed: 1,
    addedAt: 1734290000,
    lyrics: [
      { timeSec: 0, text: 'Sobre las cumbres heladas del alba' },
      { timeSec: 9, text: 'Cintas de luz bailando en el cielo' },
      { timeSec: 18, text: 'El viento lleva acordes de plata' },
    ],
  },
  {
    id: 'neon-lights',
    title: 'Neon Lights',
    artist: 'XanderAI',
    album: 'Harbor Reflections',
    durationSec: 192,
    coverUrl: '/src/assets/images/cover_neon_lights_1797436874311.jpg',
    sourceType: 'synth',
    synthSeed: 2,
    addedAt: 1734280000,
    lyrics: [
      { timeSec: 0, text: 'Torres de cristal frente a la bahía' },
      { timeSec: 10, text: 'Lluvia nocturna y destellos de cobalto' },
      { timeSec: 20, text: 'La ciudad late al ritmo de cada bajo' },
    ],
  },
  {
    id: 'beyond-the-stars',
    title: 'Beyond the Stars',
    artist: 'Dreamer',
    album: 'Aurora Horizons',
    durationSec: 250,
    coverUrl: '/src/assets/images/cover_skyborn_1797436874640.jpg',
    sourceType: 'synth',
    synthSeed: 3,
    addedAt: 1734270000,
  },
  {
    id: 'galaxy-ride',
    title: 'Galaxy Ride',
    artist: 'XanderAI',
    album: 'Luma Sessions Vol. I',
    durationSec: 209,
    coverUrl: '/src/assets/images/cover_night_dreams_1797436872645.jpg',
    sourceType: 'synth',
    synthSeed: 4,
    addedAt: 1734260000,
  },
  {
    id: 'harbor-echoes',
    title: 'Harbor Echoes',
    artist: 'Aethel',
    album: 'Harbor Reflections',
    durationSec: 188,
    coverUrl: '/src/assets/images/cover_neon_lights_1797436874311.jpg',
    sourceType: 'synth',
    synthSeed: 5,
    addedAt: 1734250000,
  },
];

export const INITIAL_VIDEOS: VideoMediaItem[] = [
  {
    id: 'city-horizon-video',
    title: 'Twilight Skyline Session',
    folder: 'XanderAI Visuals',
    durationSec: 137,
    resolution: '1920×1080',
    sizeLabel: '48.4 MB',
    posterUrl: '/src/assets/images/video_city_horizon_1797436874224.jpg',
    sourceType: 'generated',
  },
];

export const INITIAL_PLAYLISTS: PlaylistItem[] = [
  {
    id: 'pl-hits',
    name: 'Mis Hits',
    accentGradient: 'from-amber-400 to-orange-500',
    trackIds: ['night-dreams', 'neon-lights', 'skyborn'],
  },
  {
    id: 'pl-chill',
    name: 'Chill Vibes',
    accentGradient: 'from-sky-400 to-indigo-500',
    trackIds: ['skyborn', 'beyond-the-stars', 'harbor-echoes'],
  },
  {
    id: 'pl-focus',
    name: 'Night Focus',
    accentGradient: 'from-violet-500 to-fuchsia-500',
    trackIds: ['galaxy-ride', 'night-dreams'],
  },
];

export function formatTime(seconds: number): string {
  const s = Math.max(0, Math.floor(seconds));
  const mins = Math.floor(s / 60);
  const secs = s % 60;
  return `${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}`;
}
