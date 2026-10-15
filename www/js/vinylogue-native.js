// Vinylogue Native Kotlin Bridge for Android Container
(function (root, factory) {
  if (typeof define === 'function' && define.amd) {
    define([], factory);
  } else if (typeof module === 'object' && module.exports) {
    module.exports = factory();
  } else {
    root.VinylogueNative = factory();
  }
})(typeof self !== 'undefined' ? self : this, function () {
  'use strict';

  function getPlugin() {
    if (typeof window !== 'undefined' && window.Capacitor && window.Capacitor.Plugins) {
      return window.Capacitor.Plugins.VinylogueNative || null;
    }
    return null;
  }

  const VinylogueNative = {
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
        console.error('[VinylogueNative] playTrack failed:', err);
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
          tag: tag || 'VinylogueWeb',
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
    }
  };

  return VinylogueNative;
});
