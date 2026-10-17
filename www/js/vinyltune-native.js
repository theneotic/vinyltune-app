// Vinyltune Native Kotlin Bridge for Android Container
(function (root, factory) {
  if (typeof define === 'function' && define.amd) {
    define([], factory);
  } else if (typeof module === 'object' && module.exports) {
    module.exports = factory();
  } else {
    root.VinyltuneNative = factory();
  }
})(typeof self !== 'undefined' ? self : this, function () {
  'use strict';

  function getPlugin() {
    if (typeof window !== 'undefined' && window.Capacitor && window.Capacitor.Plugins) {
      return window.Capacitor.Plugins.VinyltuneNative || null;
    }
    return null;
  }

  const VinyltuneNative = {
    isAvailable: function () {
      return !!getPlugin();
    },

    playTrack: async function (track) {
      const plugin = getPlugin();
      if (!plugin) return { success: false, fallback: true };
      try {
        return await plugin.playTrack({
          url: track.url || track.audioUrl || '',
          title: track.title || 'Unknown Title',
          artist: track.artist || track.artistName || 'Unknown Artist',
          coverUrl: track.coverUrl || track.artwork || ''
        });
      } catch (err) {
        console.error('[VinyltuneNative] playTrack failed:', err);
        throw err;
      }
    },

    pauseTrack: async function () {
      const plugin = getPlugin();
      if (!plugin) return { success: false };
      return await plugin.pauseTrack();
    },

    resumeTrack: async function () {
      const plugin = getPlugin();
      if (!plugin) return { success: false };
      return await plugin.resumeTrack();
    },

    seekTrack: async function (positionMs) {
      const plugin = getPlugin();
      if (!plugin) return { success: false };
      return await plugin.seekTrack({ positionMs: Math.floor(positionMs) });
    },

    getPlaybackState: async function () {
      const plugin = getPlugin();
      if (!plugin) return { isPlaying: false, currentPositionMs: 0, durationMs: 0 };
      return await plugin.getPlaybackState();
    },

    setVintageEqualizer: async function (enabled) {
      const plugin = getPlugin();
      if (!plugin) return { enabled: false };
      return await plugin.setVintageEqualizer({ enabled: !!enabled });
    },

    saveSong: async function (song) {
      const plugin = getPlugin();
      if (!plugin) return { success: false };
      return await plugin.saveSong({
        songId: String(song.id || song.songId || song.trackId || ''),
        title: song.title || '',
        artistId: song.artistId || null,
        artistName: song.artist || song.artistName || '',
        albumId: song.albumId || null,
        albumTitle: song.album || song.albumTitle || null,
        durationMs: Math.floor((song.duration || 0) * (song.duration < 1000 ? 1000 : 1)),
        coverUrl: song.artwork || song.coverUrl || null,
        audioUrl: song.url || song.audioUrl || null,
        isLiked: !!song.isLiked,
        inLibrary: song.inLibrary !== false,
        playCount: song.playCount || 0,
        totalPlayTimeMs: song.totalPlayTimeMs || 0,
        lastPlayedAt: song.lastPlayedAt || Date.now()
      });
    },

    getLibrarySongs: async function () {
      const plugin = getPlugin();
      if (!plugin) return [];
      const res = await plugin.getLibrarySongs();
      return (res && res.songs) || [];
    },

    recordPlayEvent: async function (songId, playMs, completed) {
      const plugin = getPlugin();
      if (!plugin) return { recorded: false };
      return await plugin.recordPlayEvent({
        songId: String(songId),
        playMs: Math.floor(playMs || 0),
        completed: !!completed
      });
    },

    toggleLiked: async function (songId, isLiked) {
      const plugin = getPlugin();
      if (!plugin) return { isLiked: false };
      return await plugin.toggleLiked({
        songId: String(songId),
        isLiked: !!isLiked
      });
    },

    getLogs: async function () {
      const plugin = getPlugin();
      if (!plugin) return [];
      const res = await plugin.getLogs();
      return (res && res.logs) || [];
    },

    clearLogs: async function () {
      const plugin = getPlugin();
      if (!plugin) return { success: false };
      return await plugin.clearLogs();
    },

    exportLogs: async function () {
      const plugin = getPlugin();
      if (!plugin) throw new Error('Native plugin not available');
      return await plugin.exportLogs();
    },

    log: async function (level, tag, message) {
      const plugin = getPlugin();
      if (!plugin) return;
      try {
        await plugin.logMessage({
          level: typeof level === 'number' ? level : 4, // 4 = INFO
          tag: tag || 'VinyltuneWeb',
          message: String(message)
        });
      } catch (_) {}
    },

    isIncognito: async function () {
      const plugin = getPlugin();
      if (!plugin) return false;
      const res = await plugin.isIncognito();
      return res && !!res.isIncognito;
    },

    toggleIncognito: async function () {
      const plugin = getPlugin();
      if (!plugin) return false;
      const res = await plugin.toggleIncognito();
      return res && !!res.isIncognito;
    },

    createBackup: async function () {
      const plugin = getPlugin();
      if (!plugin) throw new Error('Native plugin not available');
      return await plugin.createBackup();
    },

    restoreBackup: async function (filePath) {
      const plugin = getPlugin();
      if (!plugin) throw new Error('Native plugin not available');
      return await plugin.restoreBackup({ filePath: filePath });
    },

    // ── Google Account Sign-In & YouTube Music Integration ──
    launchGoogleLogin: async function () {
      const plugin = getPlugin();
      if (!plugin) return { success: false, reason: 'plugin_unavailable' };
      return await plugin.launchGoogleLogin();
    },

    getGoogleAccount: async function () {
      const plugin = getPlugin();
      if (!plugin) return { isLoggedIn: false };
      return await plugin.getGoogleAccount();
    },

    logoutGoogle: async function () {
      const plugin = getPlugin();
      if (!plugin) return { success: false };
      return await plugin.logoutGoogle();
    },

    // ── Spotify Account Sign-In & Library Integration ──
    launchSpotifyLogin: async function () {
      const plugin = getPlugin();
      if (!plugin) return { success: false, reason: 'plugin_unavailable' };
      return await plugin.launchSpotifyLogin();
    },

    getSpotifyAccount: async function () {
      const plugin = getPlugin();
      if (!plugin) return { isLoggedIn: false };
      return await plugin.getSpotifyAccount();
    },

    getSpotifyPlaylists: async function () {
      const plugin = getPlugin();
      if (!plugin) return { playlists: [] };
      return await plugin.getSpotifyPlaylists();
    },

    importSpotifyPlaylist: async function (playlistId) {
      const plugin = getPlugin();
      if (!plugin) return { tracksCount: 0, tracks: [] };
      return await plugin.importSpotifyPlaylist({ playlistId: playlistId });
    },

    logoutSpotify: async function () {
      const plugin = getPlugin();
      if (!plugin) return { success: false };
      return await plugin.logoutSpotify();
    },

    // ── Live Synced LRC Lyrics ──
    getSyncedLyrics: async function (title, artist, durationSec) {
      const plugin = getPlugin();
      if (!plugin) return { hasSynced: false, lines: [] };
      return await plugin.getSyncedLyrics({
        title: title || '',
        artist: artist || '',
        durationSec: Math.floor(durationSec || 0)
      });
    },

    // ── Audio FX & Hardware Presets ──
    setEqualizerPreset: async function (preset) {
      const plugin = getPlugin();
      if (!plugin) return { preset: preset };
      return await plugin.setEqualizerPreset({ preset: preset });
    },

    setPlaybackSpeed: async function (speed) {
      const plugin = getPlugin();
      if (!plugin) return { speed: speed };
      return await plugin.setPlaybackSpeed({ speed: parseFloat(speed) || 1.0 });
    },

    // ── YouTube Music Auth & Sync ──
    loginYouTubeMusic: async function () {
      const plugin = getPlugin();
      if (!plugin) return { success: false };
      return await plugin.loginYouTubeMusic();
    },

    getYouTubeAccount: async function () {
      const plugin = getPlugin();
      if (!plugin) return { isLoggedIn: false, name: 'Guest Listener' };
      return await plugin.getYouTubeAccount();
    },

    logoutYouTubeMusic: async function () {
      const plugin = getPlugin();
      if (!plugin) return { success: false };
      return await plugin.logoutYouTubeMusic();
    },

    syncYouTubeLibrary: async function (options) {
      const plugin = getPlugin();
      if (!plugin) return { success: false };
      return await plugin.syncYouTubeLibrary(options || {});
    },

    // ── Offline Downloads ──
    startDownload: async function (track) {
      const plugin = getPlugin();
      if (!plugin) return { status: 'FAILED' };
      return await plugin.startDownload({
        songId: String(track.id || track.songId),
        audioUrl: track.url || track.audioUrl || '',
        title: track.title || 'Unknown Track',
        artist: track.artist || track.artistName || 'Unknown Artist',
        album: track.album || track.albumTitle || '',
        coverUrl: track.coverUrl || track.artwork || ''
      });
    },

    pauseDownload: async function (songId) {
      const plugin = getPlugin();
      if (!plugin) return { status: 'FAILED' };
      return await plugin.pauseDownload({ songId: String(songId) });
    },

    removeDownload: async function (songId) {
      const plugin = getPlugin();
      if (!plugin) return { status: 'FAILED' };
      return await plugin.removeDownload({ songId: String(songId) });
    },

    getDownloads: async function () {
      const plugin = getPlugin();
      if (!plugin) return { downloads: [] };
      return await plugin.getDownloads();
    },

    getStorageUsage: async function () {
      const plugin = getPlugin();
      if (!plugin) return { totalBytes: 0, totalMb: 0, totalTracks: 0 };
      return await plugin.getStorageUsage();
    },

    clearDownloads: async function () {
      const plugin = getPlugin();
      if (!plugin) return { success: false };
      return await plugin.clearDownloads();
    },

    // ── Acoustic Music Recognition (Microphone Fingerprint) ──
    startMusicRecognition: async function () {
      const plugin = getPlugin();
      if (!plugin) return { matched: false };
      return await plugin.startMusicRecognition();
    },

    stopMusicRecognition: async function () {
      const plugin = getPlugin();
      if (!plugin) return { stopped: true };
      return await plugin.stopMusicRecognition();
    },

    getRecentRecognitions: async function (limit) {
      const plugin = getPlugin();
      if (!plugin) return { recognitions: [] };
      return await plugin.getRecentRecognitions({ limit: limit || 20 });
    },

    // ── Listening Stats & Analytics ──
    getListeningStats: async function () {
      const plugin = getPlugin();
      if (!plugin) return { totalPlayTimeMs: 0, totalHours: 0, totalPlaybacks: 0, topSongs: [], topArtists: [] };
      return await plugin.getListeningStats();
    },

    // ── Appearance & Customization ──
    getAppearanceSettings: async function () {
      const plugin = getPlugin();
      if (!plugin) return { dynamicThemeEnabled: true, amoledPureBlack: true, accentColor: '#D4AF37', playerBackdropMode: 'atmospheric_blur', layoutDensity: 'expressive' };
      return await plugin.getAppearanceSettings();
    },

    saveAppearanceSettings: async function (settings) {
      const plugin = getPlugin();
      if (!plugin) return { success: false };
      return await plugin.saveAppearanceSettings(settings || {});
    },

    // ── Sleep Timer ──
    setSleepTimer: async function (minutes) {
      const plugin = getPlugin();
      if (!plugin) return { minutes: 0, status: 'cancelled' };
      return await plugin.setSleepTimer({ minutes: parseInt(minutes, 10) || 0 });
    },

    getSleepTimerRemaining: async function () {
      const plugin = getPlugin();
      if (!plugin) return { remainingMs: 0, remainingMinutes: 0, isActive: false };
      return await plugin.getSleepTimerRemaining();
    }
  };

  return VinyltuneNative;
});



if (typeof window !== "undefined") { window.VinylogueNative = window.VinyltuneNative; }
