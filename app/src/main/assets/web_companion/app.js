/* RNA. TV Local Web Companion — Pure Vanilla JS (ES2018+, 1:1 Mobile UI Parity) */
(function () {
  "use strict";

  // ── BITMASK INDICES (Exact match with XboxButtonBits in RnaControllerNetworkBridge.kt)
  const BIT = {
    A: 0,
    B: 1,
    X: 2,
    Y: 3,
    LB: 4,
    RB: 5,
    THUMBL: 6,
    THUMBR: 7,
    START: 8,
    SELECT: 9,
    MODE: 10,
    DPAD_UP: 11,
    DPAD_DOWN: 12,
    DPAD_LEFT: 13,
    DPAD_RIGHT: 14,
    LT: 15,
    RT: 16
  };

  // ── INLINE MATERIAL-STYLE SVG ICON LIBRARY ──────────────────────────────────────────
  function svg(paths, size = 20, strokeWidth = 0) {
    if (strokeWidth > 0) {
      return `<svg width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="${strokeWidth}" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${paths}</svg>`;
    }
    return `<svg width="${size}" height="${size}" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">${paths}</svg>`;
  }

  const ICONS = {
    gamepad: (s = 20) => svg('<path d="M21 6H3c-1.1 0-2 .9-2 2v8c0 1.1.9 2 2 2h18c1.1 0 2-.9 2-2V8c0-1.1-.9-2-2-2zm-10 7H8v3H6v-3H3v-2h3V8h2v3h3v2zm4.5 2c-.83 0-1.5-.67-1.5-1.5s.67-1.5 1.5-1.5 1.5.67 1.5 1.5-.67 1.5-1.5 1.5zm4-3c-.83 0-1.5-.67-1.5-1.5S18.67 9 19.5 9s1.5.67 1.5 1.5-.67 1.5-1.5 1.5z"/>', s),
    home: (s = 20) => svg('<path d="M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z"/>', s),
    download: (s = 20) => svg('<path d="M19 9h-4V3H9v6H5l7 7 7-7zM5 18v2h14v-2H5z"/>', s),
    settings: (s = 20) => svg('<path d="M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58a.49.49 0 0 0 .12-.61l-1.92-3.32a.488.488 0 0 0-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54a.484.484 0 0 0-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96c-.22-.08-.47 0-.59.22L2.74 8.87c-.12.21-.08.47.12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58a.49.49 0 0 0-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32c.12-.22.07-.47-.12-.61l-2.01-1.58zM12 15.6c-1.98 0-3.6-1.62-3.6-3.6s1.62-3.6 3.6-3.6 3.6 1.62 3.6 3.6-1.62 3.6-3.6 3.6z"/>', s),
    arrowForward: (s = 22) => svg('<path d="M12 4l-1.41 1.41L16.17 11H4v2h12.17l-5.58 5.59L12 20l8-8z"/>', s),
    arrowBack: (s = 22) => svg('<path d="M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z"/>', s),
    chevronRight: (s = 20) => svg('<path d="M10 6L8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z"/>', s),
    build: (s = 18) => svg('<path d="M22.7 19l-9.1-9.1c.9-2.3.4-5-1.5-6.9-2-2-5-2.4-7.4-1.3L9 6 6 9 1.6 4.7C.4 7.1.9 10.1 2.9 12.1c1.9 1.9 4.6 2.4 6.9 1.5l9.1 9.1c.4.4 1 .4 1.4 0l2.3-2.3c.5-.4.5-1.1.1-1.4z"/>', s),
    wifi: (s = 20) => svg('<path d="M1 9l2 2c4.97-4.97 13.03-4.97 18 0l2-2C16.93 2.93 7.08 2.93 1 9zm8 8l3 3 3-3c-1.65-1.66-4.34-1.66-6 0zm-4-4l2 2c2.76-2.76 7.24-2.76 10 0l2-2C15.14 9.14 8.87 9.14 5 13z"/>', s),
    close: (s = 20) => svg('<path d="M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z"/>', s),
    fullscreen: (s = 18) => svg('<path d="M7 14H5v5h5v-2H7v-3zm-2-4h2V7h3V5H5v5zm12 7h-3v2h5v-5h-2v3zM14 5v2h3v3h2V5h-5z"/>', s),
    fullscreenExit: (s = 18) => svg('<path d="M5 16h3v3h2v-5H5v2zm3-8H5v2h5V5H8v3zm6 11h2v-3h3v-2h-5v5zm2-11V5h-2v5h5V8h-3z"/>', s),
    edit: (s = 18) => svg('<path d="M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a.996.996 0 0 0 0-1.41l-2.34-2.34a.996.996 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z"/>', s),
    refresh: (s = 18) => svg('<path d="M17.65 6.35A7.958 7.958 0 0 0 12 4c-4.42 0-7.99 3.58-7.99 8s3.57 8 7.99 8c3.73 0 6.84-2.55 7.73-6h-2.08A5.99 5.99 0 0 1 12 18c-3.31 0-6-2.69-6-6s2.69-6 6-6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z"/>', s),
    openNew: (s = 18) => svg('<path d="M19 19H5V5h7V3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14c1.1 0 2-.9 2-2v-7h-2v7zM14 3v2h3.59l-9.83 9.83 1.41 1.41L19 6.41V10h2V3h-7z"/>', s),
    check: (s = 18) => svg('<path d="M9 16.17L4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z"/>', s),
    apk: (s = 22) => svg('<path d="M17 1.01L7 1c-1.1 0-2 .9-2 2v18c0 1.1.9 2 2 2h10c1.1 0 2-.9 2-2V3c0-1.1-.9-1.99-2-1.99zM17 19H7V5h10v14zm-1-6h-3V9h-2v4H8l4 4 4-4z"/>', s),
    linkOff: (s = 18) => svg('<path d="M17 7h-4v1.9h4c1.71 0 3.1 1.39 3.1 3.1 0 1.43-.98 2.63-2.31 2.98l1.46 1.46C20.88 15.61 22 13.95 22 12c0-2.76-2.24-5-5-5zm-1 4h-2.19l2 2H16v-2zM2 4.27l3.11 3.11C3.29 8.12 2 9.91 2 12c0 2.76 2.24 5 5 5h4v-1.9H7c-1.71 0-3.1-1.39-3.1-3.1 0-1.59 1.21-2.9 2.76-3.07L8.73 11H8v2h2.73L13 15.27V17h1.73l4.01 4L20 19.74 3.27 3 2 4.27z"/>', s),
    link: (s = 18) => svg('<path d="M3.9 12c0-1.71 1.39-3.1 3.1-3.1h4V7H7c-2.76 0-5 2.24-5 5s2.24 5 5 5h4v-1.9H7c-1.71 0-3.1-1.39-3.1-3.1zM8 13h8v-2H8v2zm9-6h-4v1.9h4c1.71 0 3.1 1.39 3.1 3.1s-1.39 3.1-3.1 3.1h-4V17h4c2.76 0 5-2.24 5-5s-2.24-5-5-5z"/>', s),
    tune: (s = 18) => svg('<path d="M3 17v2h6v-2H3zM3 5v2h10V5H3zm10 16v-2h8v-2h-8v-2h-2v6h2zM7 9v2H3v2h4v2h2V9H7zm14 4v-2H11v2h10zm-6-4h2V7h4V5h-4V3h-2v6z"/>', s),
    font: (s = 18) => svg('<path d="M9.93 13.5h4.14L12 7.98zM20 2H4c-1.1 0-2 .9-2 2v16c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm-4.05 16.5l-1.14-3H9.17l-1.12 3H5.96l5.11-13h1.86l5.11 13h-2.09z"/>', s),
    bolt: (s = 18) => svg('<path d="M11 21h-1l1-7H7.5c-.58 0-.57-.32-.38-.66.19-.34.05-.08.07-.12C8.48 10.94 10.42 7.54 13 3h1l-1 7h3.5c.49 0 .56.33.47.51l-.07.15C12.96 17.55 11 21 11 21z"/>', s),
    bell: (s = 18) => svg('<path d="M12 22c1.1 0 2-.9 2-2h-4a2 2 0 0 0 2 2zm6-6v-5c0-3.07-1.64-5.64-4.5-6.32V4c0-.83-.67-1.5-1.5-1.5s-1.5.67-1.5 1.5v.68C7.63 5.36 6 7.92 6 11v5l-2 2v1h16v-1l-2-2z"/>', s),
    moon: (s = 18) => svg('<path d="M12 3a9 9 0 1 0 9 9c0-.46-.04-.92-.1-1.36a5.389 5.389 0 0 1-4.4 2.26 5.403 5.403 0 0 1-3.14-9.8c-.44-.06-.9-.1-1.36-.1z"/>', s),
    info: (s = 18) => svg('<path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm1 15h-2v-6h2v6zm0-8h-2V7h2v2z"/>', s),
    remote: (s = 20) => svg('<path d="M17 5H7a5 5 0 0 0-5 5v4a5 5 0 0 0 5 5h10a5 5 0 0 0 5-5v-4a5 5 0 0 0-5-5zm-8 9H7v-2H5v-2h2V8h2v2h2v2H9v2zm6.5-1a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3zm3-3a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3z"/>', s),
    arrowDropDown: (s = 18) => svg('<path d="M7 10l5 5 5-5z"/>', s),
    moreVert: (s = 20) => svg('<path d="M12 8c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm0 2c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0 6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z"/>', s),
    key: (s = 18) => svg('<path d="M12.65 10A5.99 5.99 0 0 0 7 6c-3.31 0-6 2.69-6 6s2.69 6 6 6a5.99 5.99 0 0 0 5.65-4H17v4h4v-4h2v-4H12.65zM7 14c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2z"/>', s),
    chevronUp: (s = 22) => svg('<path d="M7.41 15.41L12 10.83l4.59 4.58L18 14l-6-6-6 6z"/>', s),
    chevronDown: (s = 22) => svg('<path d="M7.41 8.59L12 13.17l4.59-4.58L18 10l-6 6-6-6z"/>', s),
    chevronLeft: (s = 22) => svg('<path d="M15.41 7.41L14 6l-6 6 6 6 1.41-1.41L10.83 12z"/>', s),
    mouse: (s = 22) => svg('<path d="M13 1.07V9h7c0-4.08-3.05-7.44-7-7.93zM4 15c0 4.42 3.58 8 8 8s8-3.58 8-8v-4H4v4zm7-13.93C7.05 1.56 4 4.92 4 9h7V1.07z"/>', s),
    visibilityOff: (s = 16) => svg('<path d="M12 7c2.76 0 5 2.24 5 5 0 .65-.13 1.26-.36 1.83l2.92 2.92c1.51-1.26 2.7-2.89 3.43-4.75-1.73-4.39-6-7.5-11-7.5-1.4 0-2.74.25-3.98.7l2.16 2.16C10.74 7.13 11.35 7 12 7zM2 4.27l2.28 2.28.46.46A11.804 11.804 0 0 0 1 12c1.73 4.39 6 7.5 11 7.5 1.55 0 3.03-.3 4.38-.84l.42.42L19.73 22 21 20.73 3.27 3 2 4.27zM7.53 9.8l1.55 1.55c-.05.21-.08.43-.08.65 0 1.66 1.34 3 3 3 .22 0 .44-.03.65-.08l1.55 1.55c-.67.33-1.41.53-2.2.53-2.76 0-5-2.24-5-5 0-.79.2-1.53.53-2.2zm4.31-.78l3.15 3.15.02-.16c0-1.66-1.34-3-3-3l-.17.01z"/>', s),
    paste: (s = 16) => svg('<path d="M19 2h-4.18C14.4.84 13.3 0 12 0c-1.3 0-2.4.84-2.82 2H5c-1.1 0-2 .9-2 2v16c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm-7 0c.55 0 1 .45 1 1s-.45 1-1 1-1-.45-1-1 .45-1 1-1zm7 18H5V4h2v3h10V4h2v16z"/>', s),
    keyboard: (s = 16) => svg('<path d="M20 5H4c-1.1 0-1.99.9-1.99 2L2 17c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2zm-9 3h2v2h-2V8zm0 3h2v2h-2v-2zM8 8h2v2H8V8zm0 3h2v2H8v-2zm-1 2H5v-2h2v2zm0-3H5V8h2v2zm9 7H8v-2h8v2zm0-4h-2v-2h2v2zm0-3h-2V8h2v2zm3 3h-2v-2h2v2zm0-3h-2V8h2v2z"/>', s),
    globe: (s = 16) => svg('<path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-1 17.93c-3.95-.49-7-3.85-7-7.93 0-.62.08-1.21.21-1.79L9 15v1c0 1.1.9 2 2 2v1.93zm6.9-2.54c-.26-.81-1-1.39-1.9-1.39h-1v-3c0-.55-.45-1-1-1H8v-2h2c.55 0 1-.45 1-1V7h2c1.1 0 2-.9 2-2v-.41c2.93 1.19 5 4.06 5 7.41 0 2.08-.8 3.97-2.1 5.39z"/>', s),
    mic: (s = 16) => svg('<path d="M12 14c1.66 0 2.99-1.34 2.99-3L15 5c0-1.66-1.34-3-3-3S9 3.34 9 5v6c0 1.66 1.34 3 3 3zm5.3-3c0 3-2.54 5.1-5.3 5.1S6.7 14 6.7 11H5c0 3.41 2.72 6.23 6 6.72V21h2v-3.28c3.28-.48 6-3.3 6-6.72h-1.7z"/>', s),
    volumeUp: (s = 18) => svg('<path d="M3 9v6h4l5 5V4L7 9H3zm13.5 3A4.5 4.5 0 0 0 14 7.97v8.05c1.48-.73 2.5-2.25 2.5-4.02zM14 3.23v2.06c2.89.86 5 3.54 5 6.71s-2.11 5.85-5 6.71v2.06c4.01-.91 7-4.49 7-8.77s-2.99-7.86-7-8.77z"/>', s),
    volumeMute: (s = 18) => svg('<path d="M16.5 12A4.5 4.5 0 0 0 14 7.97v2.21l2.45 2.45c.03-.2.05-.41.05-.63zm2.5 0c0 .94-.2 1.82-.54 2.64l1.51 1.51C20.63 14.91 21 13.5 21 12c0-4.28-2.99-7.86-7-8.77v2.06c2.89.86 5 3.54 5 6.71zM4.27 3L3 4.27 7.73 9H3v6h4l5 5v-6.73l4.25 4.25c-.67.52-1.42.93-2.25 1.18v2.06a8.99 8.99 0 0 0 3.69-1.81L19.73 21 21 19.73l-9-9L4.27 3zM12 4L9.91 6.09 12 8.18V4z"/>', s),
    volumeDown: (s = 18) => svg('<path d="M18.5 12A4.5 4.5 0 0 0 16 7.97v8.05c1.48-.73 2.5-2.25 2.5-4.02zM5 9v6h4l5 5V4L9 9H5z"/>', s),
    recents: (s = 16) => svg('<path d="M3 5v14c0 1.1.89 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2H5c-1.11 0-2 .9-2 2zm16 14H5V5h14v14z"/>', s),
    taskbar: (s = 16) => svg('<path d="M3 13h2v-2H3v2zm0 4h2v-2H3v2zm0-8h2V7H3v2zm4 4h14v-2H7v2zm0 4h14v-2H7v2zM7 7v2h14V7H7z"/>', s),
    sparkles: (s = 18) => svg('<path d="M19 9l1.25-2.75L23 5l-2.75-1.25L19 1l-1.25 2.75L15 5l2.75 1.25L19 9zm-7.5.5L9 4 6.5 9.5 1 12l5.5 2.5L9 20l2.5-5.5L17 12l-5.5-2.5zM19 15l-1.25 2.75L15 19l2.75 1.25L19 23l1.25-2.75L23 19l-2.75-1.25L19 15z"/>', s),
    ringPhone: (s = 18) => svg('<path d="M7.58 4.08L6.15 2.65C3.75 4.48 2.17 7.3 2.03 10.5h2a8.445 8.445 0 0 1 3.55-6.42zm12.39 6.42h2c-.15-3.2-1.73-6.02-4.12-7.85l-1.42 1.43a8.495 8.495 0 0 1 3.54 6.42zM18 11c0-3.07-1.64-5.64-4.5-6.32V4c0-.83-.67-1.5-1.5-1.5s-1.5.67-1.5 1.5v.68C7.63 5.36 6 7.92 6 11v5l-2 2v1h16v-1l-2-2v-5zm-6 11c.14 0 .27-.01.4-.04.65-.14 1.18-.58 1.44-1.18.1-.24.15-.5.15-.78h-4c.01 1.1.9 2 2.01 2z"/>', s),
    add: (s = 18) => svg('<path d="M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z"/>', s),
    uploadFile: (s = 22) => svg('<path d="M14 2H6c-1.1 0-1.99.9-1.99 2L4 20c0 1.1.89 2 1.99 2H18c1.1 0 2-.9 2-2V8l-6-6zm4 18H6V4h7v5h5v11zM8 15.01l1.41 1.41L11 14.84V19h2v-4.16l1.59 1.59L16 15.01 12.01 11z"/>', s),
    screenshot: (s = 22) => svg('<path d="M17 1.01L7 1c-1.1 0-2 .9-2 2v18c0 1.1.9 2 2 2h10c1.1 0 2-.9 2-2V3c0-1.1-.9-1.99-2-1.99zM17 18H7V6h10v12zM9.5 8.5H12V7H8v4h1.5V8.5zM12 17h4v-4h-1.5v2.5H12V17z"/>', s),
    videocam: (s = 22) => svg('<path d="M17 10.5V7c0-.55-.45-1-1-1H4c-.55 0-1 .45-1 1v10c0 .55.45 1 1 1h12c.55 0 1-.45 1-1v-3.5l4 4v-11l-4 4z"/>', s),
    stop: (s = 20) => svg('<path d="M6 6h12v12H6z"/>', s),
    apps: (s = 22) => svg('<path d="M4 8h4V4H4v4zm6 12h4v-4h-4v4zm-6 0h4v-4H4v4zm0-6h4v-4H4v4zm6 0h4v-4h-4v4zm6-10v4h4V4h-4zm-6 4h4V4h-4v4zm6 6h4v-4h-4v4zm0 6h4v-4h-4v4z"/>', s),
    terminal: (s = 20) => svg('<path d="M20 4H4c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2zM7.5 17l-1.41-1.41L9.67 12 6.09 8.41 7.5 7l5 5-5 5zm10.5 0h-6v-2h6v2z"/>', s),
    send: (s = 20) => svg('<path d="M2.01 21L23 12 2.01 3 2 10l15 2-15 2z"/>', s),
    addComment: (s = 18) => svg('<path d="M21.99 4c0-1.1-.89-2-1.99-2H4c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h14l4 4-.01-18zM17 11h-4v4h-2v-4H7V9h4V5h2v4h4v2z"/>', s),
    power: (s = 18) => svg('<path d="M13 3h-2v10h2V3zm4.83 2.17l-1.42 1.42A6.92 6.92 0 0 1 19 12c0 3.87-3.13 7-7 7s-7-3.13-7-7c0-2.05.89-3.9 2.31-5.19L5.89 5.39A8.952 8.952 0 0 0 3 12c0 4.97 4.03 9 9 9s9-4.03 9-9c0-2.74-1.23-5.18-3.17-6.83z"/>', s),
    broom: (s = 18) => svg('<path d="M19.36 2.72l1.42 1.42-5.72 5.71c1.07 1.54 1.22 3.39.32 4.59L9.06 8.12c1.2-.9 3.05-.75 4.59.32l5.71-5.72M5.93 17.57c-2.01-2.01-3.24-4.41-3.58-6.65l4.88-2.09 7.44 7.44-2.09 4.88c-2.24-.34-4.64-1.57-6.65-3.58z"/>', s),
    search: (s = 18) => svg('<path d="M15.5 14h-.79l-.28-.27A6.471 6.471 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z"/>', s),
    help: (s = 18) => svg('<path d="M11 18h2v-2h-2v2zm1-16C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 18c-4.41 0-8-3.59-8-8s3.59-8 8-8 8 3.59 8 8-3.59 8-8 8zm0-14c-2.21 0-4 1.79-4 4h2c0-1.1.9-2 2-2s2 .9 2 2c0 2-3 1.75-3 5h2c0-2.25 3-2.5 3-5 0-2.21-1.79-4-4-4z"/>', s),
    play: (s = 18) => svg('<path d="M8 5v14l11-7z"/>', s),
    block: (s = 18) => svg('<path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zM4 12c0-4.42 3.58-8 8-8 1.85 0 3.55.63 4.9 1.69L5.69 16.9A7.902 7.902 0 0 1 4 12zm8 8c-1.85 0-3.55-.63-4.9-1.69L18.31 7.1A7.902 7.902 0 0 1 20 12c0 4.42-3.58 8-8 8z"/>', s),
    trash: (s = 18) => svg('<path d="M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z"/>', s),
    arrowUp: (s = 20) => svg('<path d="M7.41 15.41L12 10.83l4.59 4.58L18 14l-6-6-6 6z"/>', s),
    arrowDown: (s = 20) => svg('<path d="M7.41 8.59L12 13.17l4.59-4.58L18 10l-6 6-6-6z"/>', s),
    save: (s = 18) => svg('<path d="M17 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14c1.1 0 2-.9 2-2V7l-4-4zm-5 16c-1.66 0-3-1.34-3-3s1.34-3 3-3 3 1.34 3 3-1.34 3-3 3zm3-10H5V5h10v4z"/>', s)
  };

  // ── PERSISTENT STORAGE & STATE ──────────────────────────────────────────────────────
  function getOrCreateDeviceId() {
    let id = localStorage.getItem("rna_web_device_id");
    if (!id) {
      if (window.crypto && crypto.randomUUID) {
        id = crypto.randomUUID();
      } else {
        id = "web-" + Date.now().toString(36) + "-" + Math.random().toString(36).slice(2, 10);
      }
      localStorage.setItem("rna_web_device_id", id);
    }
    return id;
  }

  function loadJsonArray(key, fallback) {
    try {
      const raw = localStorage.getItem(key);
      if (!raw) return fallback;
      const parsed = JSON.parse(raw);
      return Array.isArray(parsed) ? parsed : fallback;
    } catch (_) {
      return fallback;
    }
  }

  const state = {
    deviceId: getOrCreateDeviceId(),
    authToken: localStorage.getItem("rna_web_auth_token") || "",
    controllerName: localStorage.getItem("rna_web_name") || "RNA Phone",
    savedTvIp: localStorage.getItem("rna_web_tv_ip") || "",
    activeTab: 0,
    isDarkTheme: localStorage.getItem("rna_web_dark") !== "0",
    perfMode: localStorage.getItem("rna_web_perf") === "1",
    updateReminders: localStorage.getItem("rna_web_reminders") !== "0",
    ppssppDefault: localStorage.getItem("rna_web_ppsspp_default") === "1",
    pspSimpleUi: localStorage.getItem("rna_web_psp_simple") === "1",
    proportionalPspAnalog: localStorage.getItem("rna_web_psp_prop") === "1",
    joystickSensitivity: parseFloat(localStorage.getItem("rna_web_sens") || "1.0") || 1.0,
    useAdbForRemote: localStorage.getItem("rna_web_adb_remote") === "1",
    fontId: localStorage.getItem("rna_web_font_id") || "default",
    pinnedPackages: loadJsonArray("rna_web_pinned_apps", []),

    // Live bootstrap / TV state
    versionName: "4.1.9",
    versionCode: 419,
    isFdroid: false,
    tvModel: "",
    fonts: [{ id: "default", name: "RNA Default" }],
    geminiModels: [
      { id: "gemini-3.5-flash-lite", name: "3.5 Flash Lite", badge: "Default" },
      { id: "gemini-3.6-flash", name: "3.6 Flash", badge: "Fast" },
      { id: "gemini-4-hydrogen", name: "4 Hydrogen", badge: "Compact" }
    ],
    selectedGeminiModel: "gemini-3.5-flash-lite",
    hasGeminiKey: false,
    agentStarterPrompts: [
      "Show TV storage, RAM & CPU info",
      "Speed up animations to 0.5x",
      "List all installed third-party apps",
      "Trim app caches to free storage"
    ],
    tvApps: [],

    // Connection / Remote state
    remoteOpen: false,
    isConnected: false,
    assignedSlot: 0,
    remoteSurfaceMode: "REMOTE", // "REMOTE" | "CONTROLLER"
    ppssppMode: false,
    volumePercent: 50,
    mutedBefore: false,
    editingTvApps: false,
    activeRemoteTab: 0, // 0=D-Pad, 1=Touchpad, 2=Beam

    // Gamepad state
    gpButtonsMask: 0,
    gpLeftX: 0,
    gpLeftY: 0,
    gpRightX: 0,
    gpRightY: 0,
    gpHatX: 0,
    gpHatY: 0,
    gpKeepAliveTimer: null,

    // WebSocket + Poll
    ws: null,
    wsAuthenticated: false,
    wsReconnectTimer: null,
    pollTimer: null,
    lastHandledPingId: "",

    // Install tab state
    installInfo: null,
    dlState: "idle", // "idle" | "downloading" | "ready" | "error"
    dlAbortController: null,
    dlBlobUrl: null,
    dlFileName: "RNA-v4.1.9.apk",
    dlErrorMsg: "",

    // Tools Workspace state
    toolsOpen: false,
    toolsTab: 0, // 0=Tools, 1=Shell&AI, 2=System, 3=ADB&Setup
    activeToolSubWindow: null, // null | "SEND_FILE" | "INSTALL_APK" | "SCREENSHOT" | "SCREEN_RECORD" | "APP_MANAGER" | "ADB_REMOTE"
    shellSubMode: 0, // 0=AI Agent, 1=Shell
    agentMessages: [],
    agentBusy: false,
    shellOutput: "$ _\n",
    bridgeStatus: {
      reachable: true,
      bridgeAllowed: true,
      tvAdbConnected: false,
      tvModel: "",
      tvAndroidVersion: "",
      message: ""
    },
    bridgeApps: [],
    appFilterIdx: 0,
    appsSearch: "",
    selectedAppForAction: null,
    shotObjectUrl: null,
    isRecording: false,
    recStartEpochMs: 0,
    recTimerHandle: null,

    // Alarm / Speech
    alarmAudioCtx: null,
    alarmInterval: null,
    loadedFonts: new Set(),
    toastTimer: null
  };

  state.ppssppMode = state.ppssppDefault;

  // ── DOM SHORTCUT ────────────────────────────────────────────────────────────────────
  const $ = (id) => document.getElementById(id);

  // ── SAFE ESCAPING & LIGHTWEIGHT MARKDOWN RENDERER ───────────────────────────────────
  function escapeHtml(str) {
    return String(str || "")
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;");
  }

  function isSafeHttpHref(rawUrl) {
    const t = String(rawUrl || "").trim();
    if (!/^https?:\/\/[^\s"'<>]+$/i.test(t)) return false;
    try {
      const u = new URL(t);
      return (u.protocol === "http:" || u.protocol === "https:") && Boolean(u.hostname);
    } catch (_) {
      return false;
    }
  }

  function trimTrailingUrlPunct(url) {
    return String(url || "").replace(/[.,;:!?)\]]+$/, "");
  }

  function renderInlineMarkdown(text) {
    const stripped = String(text || "").replace(/<!--[\s\S]*?-->/g, "");
    const tokens = [];
    const stash = (html) => {
      const id = `\u0000T${tokens.length}\u0000`;
      tokens.push(html);
      return id;
    };

    // 1. Stash inline code spans
    let s = stripped.replace(/`([^`]+)`/g, (_, code) => stash(`<code>${escapeHtml(code)}</code>`));

    // 2. Stash [label](url) links (strict http/https only)
    s = s.replace(/\[([^\]]+)\]\(([^)\s]+)\)/g, (_, label, rawUrl) => {
      const cleanLabel = escapeHtml(label.replace(/[`*_]{1,2}/g, ""));
      const url = trimTrailingUrlPunct(rawUrl);
      if (!isSafeHttpHref(url)) {
        return stash(`<span>${cleanLabel}</span>`);
      }
      return stash(
        `<a href="${escapeHtml(url)}" target="_blank" rel="noopener noreferrer" style="color:var(--accent);text-decoration:underline;">${cleanLabel}</a>`
      );
    });

    // 3. Stash bare http:// or https:// URLs
    s = s.replace(/(https?:\/\/[^\s<>"')\]]+)/gi, (match) => {
      const url = trimTrailingUrlPunct(match);
      const tail = match.slice(url.length);
      if (!isSafeHttpHref(url)) return match;
      return (
        stash(
          `<a href="${escapeHtml(url)}" target="_blank" rel="noopener noreferrer" style="color:var(--accent);text-decoration:underline;">${escapeHtml(url)}</a>`
        ) + tail
      );
    });

    // 4. Escape remaining text, then apply inline emphasis
    s = escapeHtml(s);
    s = s.replace(/\*\*([^*]+)\*\*/g, "<strong>$1</strong>");
    s = s.replace(/__([^_]+)__/g, "<strong>$1</strong>");
    s = s.replace(/~~([^~]+)~~/g, "<del>$1</del>");
    s = s.replace(/(^|[^*])\*([^*]+)\*(?!\*)/g, "$1<em>$2</em>");

    // 5. Restore stashed HTML tokens
    s = s.replace(/\u0000T(\d+)\u0000/g, (_, idx) => tokens[Number(idx)] || "");
    return s;
  }

  function renderMarkdown(md) {
    const lines = String(md || "").replace(/<!--[\s\S]*?-->/g, "").replace(/\r\n/g, "\n").split("\n");
    let out = "";
    let inList = false;
    let inCode = false;
    let codeBuf = [];

    function closeList() {
      if (inList) {
        out += "</ul>";
        inList = false;
      }
    }

    function splitTableRow(rawRow) {
      let s = rawRow.trim();
      if (s.startsWith("|")) s = s.slice(1);
      if (s.endsWith("|") && !s.endsWith("\\|")) s = s.slice(0, -1);
      const cells = [];
      let cur = "";
      for (let c = 0; c < s.length; c++) {
        if (s[c] === "\\" && c + 1 < s.length && s[c + 1] === "|") {
          cur += "|";
          c++;
        } else if (s[c] === "|") {
          cells.push(cur.trim());
          cur = "";
        } else {
          cur += s[c];
        }
      }
      cells.push(cur.trim());
      return cells;
    }

    function parseTableAlignments(rawSep) {
      const t = rawSep.trim();
      if (!t.includes("|") && !t.includes("-")) return null;
      const parts = splitTableRow(t);
      if (!parts.length) return null;
      const aligns = [];
      for (let a = 0; a < parts.length; a++) {
        const cell = parts[a].trim();
        if (!/^:?-{2,}:?$/.test(cell)) return null;
        if (cell.startsWith(":") && cell.endsWith(":")) aligns.push("center");
        else if (cell.endsWith(":")) aligns.push("right");
        else aligns.push("left");
      }
      return aligns;
    }

    for (let i = 0; i < lines.length; i++) {
      const line = lines[i];
      if (line.trim().startsWith("```")) {
        closeList();
        if (inCode) {
          out += `<pre><code>${escapeHtml(codeBuf.join("\n"))}</code></pre>`;
          codeBuf = [];
          inCode = false;
        } else {
          inCode = true;
        }
        continue;
      }
      if (inCode) {
        codeBuf.push(line);
        continue;
      }
      const trimmed = line.trim();
      if (!trimmed) {
        closeList();
        continue;
      }
      if (trimmed.includes("|") && i + 1 < lines.length) {
        const aligns = parseTableAlignments(lines[i + 1]);
        if (aligns) {
          closeList();
          const headers = splitTableRow(trimmed);
          const colCount = Math.max(headers.length, aligns.length);
          let tHtml = '<div class="md-table-wrap"><table class="md-table"><thead><tr>';
          for (let hc = 0; hc < colCount; hc++) {
            const ha = aligns[hc] || "left";
            tHtml += `<th style="text-align:${ha}">${renderInlineMarkdown(headers[hc] || "")}</th>`;
          }
          tHtml += "</tr></thead><tbody>";
          i += 2;
          while (i < lines.length) {
            const rTrim = lines[i].trim();
            if (!rTrim || !rTrim.includes("|") || rTrim.startsWith("```") || /^#{1,4}\s+/.test(rTrim)) break;
            const rowCells = splitTableRow(rTrim);
            tHtml += "<tr>";
            for (let rc = 0; rc < colCount; rc++) {
              const ra = aligns[rc] || "left";
              tHtml += `<td style="text-align:${ra}">${renderInlineMarkdown(rowCells[rc] || "")}</td>`;
            }
            tHtml += "</tr>";
            i++;
          }
          i--; // loop will increment
          tHtml += "</tbody></table></div>";
          out += tHtml;
          continue;
        }
      }
      if (/^---+$/.test(trimmed) || /^\*\*\*+$/.test(trimmed)) {
        closeList();
        out += '<hr style="border:0;border-top:1px solid var(--border);margin:10px 0;" />';
        continue;
      }
      const hMatch = trimmed.match(/^(#{1,4})\s+(.*)$/);
      if (hMatch) {
        closeList();
        const lvl = Math.min(3, hMatch[1].length);
        out += `<h${lvl}>${renderInlineMarkdown(hMatch[2])}</h${lvl}>`;
        continue;
      }
      const liMatch = trimmed.match(/^[-*•]\s+(.*)$/) || trimmed.match(/^\d+\.\s+(.*)$/);
      if (liMatch) {
        if (!inList) {
          out += "<ul>";
          inList = true;
        }
        out += `<li>${renderInlineMarkdown(liMatch[1])}</li>`;
        continue;
      }
      closeList();
      if (trimmed.startsWith("> ")) {
        out += `<p style="border-left:3px solid var(--accent);padding-left:10px;opacity:0.9;">${renderInlineMarkdown(trimmed.slice(2))}</p>`;
      } else {
        out += `<p>${renderInlineMarkdown(trimmed)}</p>`;
      }
    }
    if (inCode) {
      out += `<pre><code>${escapeHtml(codeBuf.join("\n"))}</code></pre>`;
    }
    closeList();
    return out;
  }

  // ── TOAST & NETWORK HELPERS ─────────────────────────────────────────────────────────
  function showToast(msg) {
    const bar = $("toast-bar");
    if (!bar) return;
    bar.textContent = msg;
    bar.classList.remove("hidden");
    clearTimeout(state.toastTimer);
    state.toastTimer = setTimeout(() => bar.classList.add("hidden"), 2600);
  }

  function authHeaders(extra) {
    const h = Object.assign({}, extra || {});
    if (state.authToken) {
      h["Authorization"] = `Bearer ${state.authToken}`;
    }
    return h;
  }

  function clearStaleAuthIfUnauthorized(res) {
    if (res && res.status === 401 && state.authToken) {
      state.authToken = "";
      localStorage.removeItem("rna_web_auth_token");
      state.isConnected = false;
      syncGlobalUI();
    }
  }

  async function apiGet(path) {
    const res = await fetch(path, { cache: "no-store", headers: authHeaders() });
    clearStaleAuthIfUnauthorized(res);
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    return res.json();
  }

  async function apiPost(path, bodyObj) {
    const res = await fetch(path, {
      method: "POST",
      headers: authHeaders({ "Content-Type": "application/json" }),
      body: JSON.stringify(bodyObj || {})
    });
    if (path !== "/api/pair") clearStaleAuthIfUnauthorized(res);
    if (res.status === 429) {
      let msg = "Too many failed attempts. Try again later.";
      try { const j = await res.json(); msg = j.error || msg; } catch (_) {}
      const err = new Error(msg);
      err.status = 429;
      throw err;
    }
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    return res.json();
  }

  function haptic(ms) {
    if (navigator.vibrate) {
      try { navigator.vibrate(ms); } catch (_) {}
    }
  }

  // ── FONT & THEME ENGINE ─────────────────────────────────────────────────────────────
  function applyTheme(isDark) {
    state.isDarkTheme = isDark;
    localStorage.setItem("rna_web_dark", isDark ? "1" : "0");
    const themeStr = isDark ? "dark" : "light";
    document.documentElement.setAttribute("data-theme", themeStr);
    const appEl = $("app");
    if (appEl) appEl.setAttribute("data-theme", themeStr);
    const meta = document.querySelector('meta[name="theme-color"]');
    if (meta) meta.setAttribute("content", isDark ? "#070A12" : "#F3F6FB");
    setSwitchUI("row-setting-theme", "switch-theme", isDark);
  }

  async function applyFont(fontId, syncToTv) {
    state.fontId = fontId || "default";
    localStorage.setItem("rna_web_font_id", state.fontId);
    const fontObj = state.fonts.find((f) => f.id === state.fontId);
    const displayName = fontObj ? fontObj.name : "RNA Default";
    if ($("setting-font-val")) $("setting-font-val").textContent = displayName;
    if ($("dlg-font-active-pill")) $("dlg-font-active-pill").textContent = displayName;

    if (state.fontId === "default") {
      document.documentElement.style.setProperty("--font-display", '"RNA Display", system-ui, -apple-system, sans-serif');
      document.documentElement.style.setProperty("--font-body", '"RNA Body", system-ui, -apple-system, sans-serif');
    } else {
      const familyName = `RNA Custom ${state.fontId}`;
      if (!state.loadedFonts.has(state.fontId) && window.FontFace) {
        try {
          const ff = new FontFace(familyName, `url(/fonts/${encodeURIComponent(state.fontId)}.ttf)`);
          await ff.load();
          document.fonts.add(ff);
          state.loadedFonts.add(state.fontId);
        } catch (_) {}
      }
      document.documentElement.style.setProperty("--font-display", `"${familyName}", "RNA Display", sans-serif`);
      document.documentElement.style.setProperty("--font-body", `"${familyName}", "RNA Body", sans-serif`);
    }

    if (syncToTv) {
      apiPost("/api/tv-settings", { fontId: state.fontId }).catch(() => {});
    }
  }

  function setSwitchUI(rowId, switchId, isOn) {
    const row = $(rowId);
    const sw = $(switchId);
    if (row) row.setAttribute("aria-checked", isOn ? "true" : "false");
    if (sw) sw.classList.toggle("on", !!isOn);
  }

  // ── INJECT ALL STATIC SVG ICONS ─────────────────────────────────────────────────────
  function populateIcons() {
    const map = {
      "nav-icon-home": ICONS.home(20),
      "nav-icon-install": ICONS.download(20),
      "nav-icon-settings": ICONS.settings(20),
      "hero-remote-icon": ICONS.gamepad(32),
      "hero-arrow-icon": ICONS.arrowForward(22),
      "tools-entry-icon": ICONS.build(18),
      "tools-entry-chevron": ICONS.chevronRight(20),
      "paired-wifi-icon": ICONS.wifi(20),
      "fdroid-icon-box": ICONS.apk(22),
      "fdroid-open-icon": ICONS.openNew(18),
      "install-status-icon-box": ICONS.download(22),
      "install-btn-icon": ICONS.download(18),
      "cancel-dl-icon": ICONS.close(18),
      "save-apk-icon": ICONS.check(18),
      "notes-refresh-icon": ICONS.refresh(15),
      "set-icon-rename": ICONS.edit(18),
      "set-chev-rename": ICONS.chevronRight(18),
      "set-icon-ppsspp": ICONS.gamepad(18),
      "set-icon-psp-simple": ICONS.gamepad(18),
      "set-icon-psp-prop": ICONS.tune(18),
      "set-icon-sens": ICONS.tune(18),
      "set-icon-forget": ICONS.linkOff(18),
      "set-chev-forget": ICONS.chevronRight(18),
      "set-icon-font": ICONS.font(18),
      "set-chev-font": ICONS.chevronRight(18),
      "set-icon-perf": ICONS.bolt(18),
      "set-icon-reminders": ICONS.bell(18),
      "set-icon-theme": ICONS.moon(18),
      "set-icon-version": ICONS.info(18),
      "set-icon-about": ICONS.info(18),

      // Pairing & Portrait Remote
      "pairing-head-icon": ICONS.gamepad(22),
      "icon-close-pairing": ICONS.close(20),
      "icon-pairing-edit": ICONS.edit(14),
      "icon-pin-wifi": ICONS.wifi(40),
      "pair-btn-icon": ICONS.link(18),
      "icon-mode-remote": ICONS.remote(16),
      "icon-mode-arrow": ICONS.arrowDropDown(18),
      "dd-icon-remote": ICONS.remote(18),
      "dd-icon-gamepad": ICONS.gamepad(18),
      "dd-icon-apikey": ICONS.key(18),
      "icon-remote-overflow": ICONS.moreVert(20),
      "ov-icon-edit": ICONS.edit(18),
      "ov-icon-key": ICONS.key(18),
      "ov-icon-unpair": ICONS.linkOff(18),
      "icon-close-remote-portrait": ICONS.close(20),
      "touchpad-mouse-icon": ICONS.mouse(22),
      "icon-tp-hide": ICONS.visibilityOff(15),
      "icon-beam-paste": ICONS.paste(14),
      "icon-beam-copy": ICONS.paste(16),
      "icon-beam-type": ICONS.keyboard(16),
      "icon-beam-browser": ICONS.globe(16),
      "icon-beam-download": ICONS.download(16),
      "icon-rem-back": ICONS.arrowBack(18),
      "icon-rem-home": ICONS.home(18),
      "icon-rem-type": ICONS.keyboard(18),
      "icon-rem-mic": ICONS.mic(18),
      "icon-rem-vol": ICONS.volumeUp(19),
      "icon-dock-recents": ICONS.recents(16),
      "icon-dock-taskbar": ICONS.taskbar(16),
      "icon-dock-ai": ICONS.sparkles(16),
      "icon-dock-find": ICONS.ringPhone(16),
      "btn-tv-apps-add": ICONS.add(18),
      "icon-empty-add": ICONS.add(18),

      // Gamepad Islands
      "xb-mode-arrow": ICONS.arrowDropDown(16),
      "btn-remote-fullscreen": ICONS.fullscreen(21),
      "btn-xb-fullscreen": ICONS.fullscreen(16),
      "btn-psp-fullscreen": ICONS.fullscreen(16),
      "btn-xb-unpair": ICONS.linkOff(15),
      "btn-xb-close": ICONS.close(16),
      "psp-mode-arrow": ICONS.arrowDropDown(16),
      "btn-psp-unpair": ICONS.linkOff(15),
      "btn-psp-close": ICONS.close(16),

      // Tools Workspace
      "icon-tools-back": ICONS.arrowBack(20),
      "icon-tools-apps-refresh": ICONS.refresh(20),
      "tg-icon-send": ICONS.uploadFile(22),
      "tg-icon-apk": ICONS.apk(22),
      "tg-icon-shot": ICONS.screenshot(22),
      "tg-icon-rec": ICONS.videocam(22),
      "tg-icon-apps": ICONS.apps(22),
      "tg-icon-remote": ICONS.remote(22),
      "tg-icon-manage-ai": ICONS.sparkles(22),
      "tg-icon-add-ai": ICONS.key(22),
      "tg-icon-backup": ICONS.save(22),
      "tg-icon-push": ICONS.link(22),
      "dlg-manage-ai-icon": ICONS.sparkles(20),
      "sub-icon-ai": ICONS.sparkles(16),
      "sub-icon-shell": ICONS.terminal(16),
      "icon-new-chat": ICONS.addComment(18),
      "btn-agent-scroll-up": ICONS.arrowUp(20),
      "btn-agent-scroll-down": ICONS.arrowDown(20),
      "icon-send-agent": ICONS.send(20),
      "btn-shell-scroll-up": ICONS.arrowUp(20),
      "btn-shell-scroll-down": ICONS.arrowDown(20),
      "icon-run-shell": ICONS.send(20),
      "sys-icon-trim": ICONS.broom(18),
      "sys-icon-reboot": ICONS.power(18),
      "icon-bridge-link": ICONS.link(18),
      "icon-setup-guide": ICONS.help(18),
      "icon-bridge-unlink": ICONS.linkOff(18),
      "tt-icon-0": ICONS.build(19),
      "tt-icon-1": ICONS.terminal(19),
      "tt-icon-2": ICONS.settings(19),
      "tt-icon-3": ICONS.link(19),
      "screenshot-placeholder": ICONS.screenshot(44),
      "icon-shot-cap": ICONS.screenshot(18),
      "icon-shot-save": ICONS.save(18),
      "rec-hero-circle": ICONS.videocam(38),
      "icon-rec-btn": ICONS.videocam(20),
      "icon-apps-search": ICONS.search(18),
      "ar-back": ICONS.arrowBack(17),
      "ar-home": ICONS.home(17),
      "ar-pwr": ICONS.power(17),
      "ar-vdown": ICONS.volumeDown(17),
      "ar-mute": ICONS.volumeMute(17),
      "ar-vup": ICONS.volumeUp(17),
      "icon-adb-remote-send": ICONS.send(20),

      // Dialog Icons
      "dlg-font-icon": ICONS.font(20),
      "dlg-font-close": ICONS.close(20),
      "dlg-cl-close": ICONS.close(20),
      "dlg-kbd-icon": ICONS.keyboard(22),
      "icon-kbd-send": ICONS.send(16),
      "dlg-mic-icon": ICONS.mic(22),
      "dlg-apps-close": ICONS.close(20),
      "dlg-key-icon": ICONS.key(22),
      "dlg-find-icon": ICONS.ringPhone(38)
    };

    Object.keys(map).forEach((id) => {
      const el = $(id);
      if (el) el.innerHTML = map[id];
    });

    // Portrait D-Pad arrows
    const dpadArrows = {
      DPAD_UP: ICONS.chevronUp(28),
      DPAD_DOWN: ICONS.chevronDown(28),
      DPAD_LEFT: ICONS.chevronLeft(28),
      DPAD_RIGHT: ICONS.chevronRight(28)
    };
    document.querySelectorAll(".dpad-dir").forEach((btn) => {
      const cmd = btn.getAttribute("data-dpad");
      if (dpadArrows[cmd]) btn.innerHTML = dpadArrows[cmd];
    });

    // Subwin Quick Remote D-pad circles
    const adbArrows = {
      DPAD_UP: ICONS.chevronUp(24),
      DPAD_DOWN: ICONS.chevronDown(24),
      DPAD_LEFT: ICONS.chevronLeft(24),
      DPAD_RIGHT: ICONS.chevronRight(24)
    };
    document.querySelectorAll(".adb-circle-btn").forEach((btn) => {
      const cmd = btn.getAttribute("data-remcmd");
      if (adbArrows[cmd]) btn.innerHTML = adbArrows[cmd];
    });
  }

  // ── MODAL MANAGER ───────────────────────────────────────────────────────────────────
  function openDialog(dlgId) {
    const backdrop = $("modal-backdrop");
    if (!backdrop) return;
    backdrop.querySelectorAll(".m3-dialog").forEach((d) => d.classList.add("hidden"));
    const target = $(dlgId);
    if (target) {
      target.classList.remove("hidden");
      backdrop.classList.remove("hidden");
    }
  }

  function closeAllDialogs() {
    const backdrop = $("modal-backdrop");
    if (!backdrop) return;
    backdrop.querySelectorAll(".m3-dialog").forEach((d) => d.classList.add("hidden"));
    backdrop.classList.add("hidden");
  }

  // ── RENDER HEADER / HOME / SETTINGS SYNC ────────────────────────────────────────────
  function syncGlobalUI() {
    const pill = $("status-pill");
    const pillText = $("status-pill-text");
    if (pill && pillText) {
      pill.classList.toggle("connected", state.isConnected);
      pillText.textContent = state.isConnected ? `P${state.assignedSlot || 1} LIVE` : "STANDBY";
    }

    if ($("hero-preset-pill")) {
      $("hero-preset-pill").textContent = state.ppssppDefault
        ? (state.pspSimpleUi ? "PSP" : "PPSSPP")
        : "XBOX";
    }
    if ($("hero-remote-title")) {
      $("hero-remote-title").innerHTML = state.isConnected
        ? "Open Connected<br />Remote"
        : "Launch<br />TV Remote";
    }

    if ($("home-controller-name")) $("home-controller-name").textContent = state.controllerName;
    if ($("setting-name-val")) $("setting-name-val").textContent = state.controllerName;
    if ($("pairing-controller-name")) $("pairing-controller-name").textContent = state.controllerName;
    if ($("remote-controller-badge")) {
      $("remote-controller-badge").textContent = `${state.controllerName} · P${state.assignedSlot || 1}`;
    }
    if ($("xb-name-badge")) {
      $("xb-name-badge").textContent = `${state.controllerName} · P${state.assignedSlot || 1}`;
    }

    const wifiCircle = $("paired-wifi-icon");
    const ipEl = $("home-tv-ip");
    const homeActBtn = $("btn-home-device-action");
    if (wifiCircle) wifiCircle.classList.toggle("connected", !!(state.isConnected || state.savedTvIp));

    if (ipEl && homeActBtn) {
      if (state.isConnected && state.savedTvIp) {
        ipEl.textContent = `Connected · ${state.savedTvIp}`;
        homeActBtn.textContent = "Disconnect";
        homeActBtn.classList.add("danger");
      } else if (state.savedTvIp) {
        ipEl.textContent = state.savedTvIp;
        homeActBtn.textContent = "Rename";
        homeActBtn.classList.remove("danger");
      } else {
        ipEl.textContent = "Not paired";
        homeActBtn.textContent = "Rename";
        homeActBtn.classList.remove("danger");
      }
    }

    if ($("setting-version-val")) $("setting-version-val").textContent = `v${state.versionName}`;
    if ($("install-version-badge")) $("install-version-badge").textContent = `v${state.versionName}`;
    if ($("about-version-meta")) {
      const codePart = state.versionCode ? ` (${state.versionCode})` : "";
      $("about-version-meta").textContent = `v${state.versionName}${codePart} • Created by frosty-sys (FrostySYS)`;
    }

    // Forget TV row
    const forgetWrap = $("row-forget-tv-wrap");
    if (forgetWrap) {
      if (state.savedTvIp) {
        forgetWrap.classList.remove("hidden");
        if ($("setting-forget-ip")) $("setting-forget-ip").textContent = state.savedTvIp;
      } else {
        forgetWrap.classList.add("hidden");
      }
    }

    // Settings Switches & Slider
    setSwitchUI("row-setting-ppsspp", "switch-ppsspp", state.ppssppDefault);
    setSwitchUI("row-setting-psp-simple", "switch-psp-simple", state.pspSimpleUi);
    setSwitchUI("row-setting-psp-prop", "switch-psp-prop", state.proportionalPspAnalog);
    setSwitchUI("row-setting-perf", "switch-perf", state.perfMode);
    setSwitchUI("row-setting-reminders", "switch-reminders", state.updateReminders);
    setSwitchUI("row-setting-theme", "switch-theme", state.isDarkTheme);
    setSwitchUI("row-adb-remote-toggle", "switch-adb-remote", state.useAdbForRemote);

    if ($("slider-sensitivity")) $("slider-sensitivity").value = String(state.joystickSensitivity.toFixed(1));
    if ($("setting-sens-badge")) $("setting-sens-badge").textContent = `${state.joystickSensitivity.toFixed(1)}x`;
    if ($("btn-sens-reset")) {
      $("btn-sens-reset").classList.toggle("hidden", Math.abs(state.joystickSensitivity - 1.0) <= 0.05);
    }
  }

  // ── MAIN TABS ───────────────────────────────────────────────────────────────────────
  function switchMainTab(tabIdx) {
    state.activeTab = tabIdx;
    ["tab-home", "tab-install", "tab-settings"].forEach((id, idx) => {
      const el = $(id);
      if (el) el.classList.toggle("active", idx === tabIdx);
    });
    document.querySelectorAll(".nav-pill-btn").forEach((btn) => {
      const t = parseInt(btn.getAttribute("data-tab"), 10);
      btn.classList.toggle("active", t === tabIdx);
    });
    if (tabIdx === 1 && !state.installInfo) {
      loadInstallInfo(false);
    }
  }

  // ── INSTALL TAB LOGIC ───────────────────────────────────────────────────────────────
  function formatBytesMB(bytes) {
    if (!bytes || bytes <= 0) return "0.0 MB";
    return (bytes / (1024 * 1024)).toFixed(1) + " MB";
  }

  async function loadInstallInfo(forceRefresh) {
    try {
      const url = forceRefresh ? "/api/install/info?refresh=1" : "/api/install/info";
      const data = await apiGet(url);
      state.installInfo = data;
      state.versionName = data.versionName || state.versionName;
      state.versionCode = data.versionCode || state.versionCode;
      state.isFdroid = !!data.isFdroid;

      const fdCard = $("install-fdroid-card");
      if (fdCard) {
        fdCard.classList.toggle("hidden", !state.isFdroid);
        if ($("fdroid-version-sub")) $("fdroid-version-sub").textContent = `v${state.versionName}`;
        if ($("btn-open-fdroid") && data.fdroidUrl) $("btn-open-fdroid").href = data.fdroidUrl;
      }

      if ($("install-version-badge")) {
        $("install-version-badge").textContent = data.remoteVersion || `v${state.versionName}`;
      }
      if ($("install-status-sub") && state.dlState === "idle") {
        const sizeLabel = data.apkSizeBytes > 0 ? ` · ${formatBytesMB(data.apkSizeBytes)}` : "";
        $("install-status-sub").textContent = `v${state.versionName}${sizeLabel}`;
      }
      if ($("install-notes-summary")) {
        $("install-notes-summary").innerHTML = renderInlineMarkdown(
          data.summary || data.firstSentence || `RNA. TV v${state.versionName} APK ready to download and install.`
        );
      }
      if ($("dlg-changelog-title")) {
        $("dlg-changelog-title").textContent = data.remoteVersion || `v${state.versionName}`;
      }
      if ($("dlg-changelog-body")) {
        $("dlg-changelog-body").innerHTML = renderMarkdown(data.releaseNotes || "");
      }
    } catch (_) {
      if ($("install-notes-summary")) {
        $("install-notes-summary").textContent = "Could not load release info.";
      }
    }
  }

  function setInstallDlUI(mode, pct, loaded, total, errMsg) {
    state.dlState = mode;
    const box = $("install-status-icon-box");
    const sub = $("install-status-sub");
    const idleBox = $("install-idle-actions");
    const progBox = $("install-downloading-box");
    const readyBox = $("install-ready-actions");
    const btnText = $("install-btn-text");

    if (box) {
      box.classList.remove("ready", "error");
      if (mode === "ready") {
        box.classList.add("ready");
        box.innerHTML = ICONS.check(22);
      } else if (mode === "error") {
        box.classList.add("error");
        box.innerHTML = ICONS.info(22);
      } else {
        box.innerHTML = ICONS.download(22);
      }
    }

    if (idleBox) idleBox.classList.toggle("hidden", mode === "downloading" || mode === "ready");
    if (progBox) progBox.classList.toggle("hidden", mode !== "downloading");
    if (readyBox) readyBox.classList.toggle("hidden", mode !== "ready");

    if (mode === "downloading") {
      if (sub) sub.textContent = `Downloading v${state.versionName}...`;
      if ($("install-progress-fill")) $("install-progress-fill").style.width = `${pct}%`;
      if ($("install-progress-pct")) $("install-progress-pct").textContent = `${pct}%`;
      if ($("install-progress-mb")) {
        $("install-progress-mb").textContent = total > 0
          ? `${formatBytesMB(loaded)} / ${formatBytesMB(total)}`
          : formatBytesMB(loaded);
      }
    } else if (mode === "ready") {
      if (sub) sub.textContent = "Ready to install";
    } else if (mode === "error") {
      if (sub) sub.textContent = errMsg || "Download failed";
      if (btnText) btnText.textContent = "Retry";
    } else {
      const sz = state.installInfo && state.installInfo.apkSizeBytes > 0
        ? ` · ${formatBytesMB(state.installInfo.apkSizeBytes)}`
        : "";
      if (sub) sub.textContent = `v${state.versionName}${sz}`;
      if (btnText) btnText.textContent = "Download & Install";
    }
  }

  function triggerApkBlobDownload() {
    if (!state.dlBlobUrl) return;
    const a = document.createElement("a");
    a.href = state.dlBlobUrl;
    a.download = state.dlFileName;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
  }

  async function startApkDownload() {
    if (state.dlState === "downloading") return;
    if (state.dlBlobUrl) {
      URL.revokeObjectURL(state.dlBlobUrl);
      state.dlBlobUrl = null;
    }
    const ctrl = new AbortController();
    state.dlAbortController = ctrl;
    state.dlFileName = `RNA-v${state.versionName}.apk`;
    setInstallDlUI("downloading", 0, 0, state.installInfo ? state.installInfo.apkSizeBytes : 0, "");

    try {
      const res = await fetch("/api/install/rna.apk", { signal: ctrl.signal });
      if (!res.ok) throw new Error(`Server returned ${res.status}`);
      const contentLen = parseInt(res.headers.get("Content-Length") || "0", 10) ||
        (state.installInfo ? state.installInfo.apkSizeBytes : 0);

      if (!res.body || !res.body.getReader) {
        const blob = await res.blob();
        state.dlBlobUrl = URL.createObjectURL(blob);
        setInstallDlUI("ready", 100, blob.size, blob.size, "");
        triggerApkBlobDownload();
        return;
      }

      const reader = res.body.getReader();
      const chunks = [];
      let received = 0;
      let lastUpdate = 0;

      while (true) {
        const { done, value } = await reader.read();
        if (done) break;
        chunks.push(value);
        received += value.byteLength;
        const now = performance.now();
        if (now - lastUpdate > 80 || (contentLen > 0 && received >= contentLen)) {
          lastUpdate = now;
          const pct = contentLen > 0 ? Math.min(100, Math.round((received * 100) / contentLen)) : 0;
          setInstallDlUI("downloading", pct, received, contentLen, "");
        }
      }

      const finalBlob = new Blob(chunks, { type: "application/vnd.android.package-archive" });
      state.dlBlobUrl = URL.createObjectURL(finalBlob);
      setInstallDlUI("ready", 100, received, contentLen || received, "");
      triggerApkBlobDownload();
    } catch (err) {
      if (err && err.name === "AbortError") {
        setInstallDlUI("idle", 0, 0, 0, "");
      } else {
        setInstallDlUI("error", 0, 0, 0, (err && err.message) || "Download failed");
      }
    } finally {
      state.dlAbortController = null;
    }
  }

  // ── WEBSOCKET + FALLBACK POLLING ────────────────────────────────────────────────────
  function connectWebSocket() {
    if (!state.authToken) return;
    if (state.ws && (state.ws.readyState === WebSocket.OPEN || state.ws.readyState === WebSocket.CONNECTING)) {
      return;
    }
    const proto = location.protocol === "https:" ? "wss:" : "ws:";
    const wsUrl = `${proto}//${location.host}/ws`;
    try {
      const ws = new WebSocket(wsUrl);
      state.ws = ws;
      ws.onopen = () => {
        ws.send(JSON.stringify({
          type: "AUTH",
          token: state.authToken,
          deviceId: state.deviceId,
          slot: state.assignedSlot || 1
        }));
        state.wsAuthenticated = true;
      };
      ws.onmessage = (ev) => {
        if (typeof ev.data !== "string") return;
        if (ev.data.startsWith("STATUS|")) {
          const parts = ev.data.split("|");
          const vol = parseInt(parts[1] || "", 10);
          if (!isNaN(vol)) updateVolumeUI(vol);
          const pingId = parts[2] || "";
          const ageMs = parseInt(parts[3] || "999999", 10);
          if (pingId && pingId !== state.lastHandledPingId && ageMs <= 25000) {
            state.lastHandledPingId = pingId;
            triggerFindMyPhoneAlert();
          }
        }
      };
      ws.onclose = () => {
        state.wsAuthenticated = false;
        state.ws = null;
        clearTimeout(state.wsReconnectTimer);
        state.wsReconnectTimer = setTimeout(connectWebSocket, 2200);
      };
      ws.onerror = () => {
        try { ws.close(); } catch (_) {}
      };
    } catch (_) {}
  }

  function startPollLoop() {
    clearInterval(state.pollTimer);
    state.pollTimer = setInterval(async () => {
      if (state.ws && state.ws.readyState === WebSocket.OPEN) return;
      try {
        const res = await apiGet("/api/poll");
        if (typeof res.volumePercent === "number") updateVolumeUI(res.volumePercent);
        if (res.findPhonePingId && res.findPhonePingId !== state.lastHandledPingId && res.findPhoneAgeMs <= 25000) {
          state.lastHandledPingId = res.findPhonePingId;
          triggerFindMyPhoneAlert();
        }
      } catch (_) {}
    }, 2400);
  }

  function triggerFindMyPhoneAlert() {
    openDialog("dlg-find-phone");
    haptic([400, 250, 400, 250, 400, 250, 400]);
    stopFindAlarmSound();
    try {
      const AudioCtx = window.AudioContext || window.webkitAudioContext;
      if (AudioCtx) {
        const ctx = new AudioCtx();
        state.alarmAudioCtx = ctx;
        const beep = () => {
          const osc = ctx.createOscillator();
          const gain = ctx.createGain();
          osc.type = "triangle";
          osc.frequency.setValueAtTime(880, ctx.currentTime);
          osc.frequency.setValueAtTime(1046, ctx.currentTime + 0.16);
          gain.gain.setValueAtTime(0.32, ctx.currentTime);
          gain.gain.exponentialRampToValueAtTime(0.001, ctx.currentTime + 0.42);
          osc.connect(gain);
          gain.connect(ctx.destination);
          osc.start();
          osc.stop(ctx.currentTime + 0.43);
          haptic(300);
        };
        beep();
        state.alarmInterval = setInterval(beep, 900);
      }
    } catch (_) {}
  }

  function stopFindAlarmSound() {
    clearInterval(state.alarmInterval);
    state.alarmInterval = null;
    if (state.alarmAudioCtx) {
      try { state.alarmAudioCtx.close(); } catch (_) {}
      state.alarmAudioCtx = null;
    }
  }

  // ── PAIRING & REMOTE CONNECTION ─────────────────────────────────────────────────────
  function openRemoteModal(initialModeOverride) {
    state.remoteOpen = true;
    $("remote-modal").classList.remove("hidden");
    if (initialModeOverride) {
      state.remoteSurfaceMode = initialModeOverride;
    } else if (!state.isConnected) {
      state.remoteSurfaceMode = state.ppssppDefault ? "CONTROLLER" : "REMOTE";
    }
    if (state.isConnected) {
      showConnectedRemoteSurface();
    } else {
      showPairingView();
    }
  }

  function isDocFullscreen() {
    return Boolean(
      document.fullscreenElement ||
      document.webkitFullscreenElement ||
      document.mozFullScreenElement ||
      document.msFullscreenElement
    );
  }

  function syncFullscreenButtons() {
    const active = isDocFullscreen();
    const label = active ? "Exit Full Screen" : "Full Screen";
    [
      ["btn-remote-fullscreen", 21],
      ["btn-xb-fullscreen", 16],
      ["btn-psp-fullscreen", 16]
    ].forEach(([id, sz]) => {
      const el = $(id);
      if (!el) return;
      el.innerHTML = active ? ICONS.fullscreenExit(sz) : ICONS.fullscreen(sz);
      el.setAttribute("aria-label", label);
      el.setAttribute("title", label);
      el.classList.toggle("is-active", active);
    });
  }

  function exitFullscreenQuietly() {
    if (!isDocFullscreen()) return;
    try {
      const fn = document.exitFullscreen || document.webkitExitFullscreen || document.mozCancelFullScreen || document.msExitFullscreen;
      if (fn) {
        const res = fn.call(document);
        if (res && typeof res.catch === "function") res.catch(() => {});
      }
    } catch (_) {}
  }

  function toggleControllerFullscreen() {
    if (isDocFullscreen()) {
      exitFullscreenQuietly();
      return;
    }
    const root = document.documentElement;
    const req = root.requestFullscreen || root.webkitRequestFullscreen || root.mozRequestFullScreen || root.msRequestFullscreen;
    if (!req) {
      showToast("Full screen not supported in this browser");
      return;
    }
    try {
      let res;
      if (req === root.requestFullscreen) {
        res = req.call(root, { navigationUI: "hide" });
      } else {
        res = req.call(root);
      }
      if (res && typeof res.catch === "function") {
        res.catch(() => {
          try {
            const retry = req.call(root);
            if (retry && typeof retry.catch === "function") retry.catch(() => showToast("Unable to enter full screen"));
          } catch (_) {
            showToast("Unable to enter full screen");
          }
        });
      }
    } catch (_) {
      showToast("Unable to enter full screen");
    }
  }

  function closeRemoteModal() {
    state.remoteOpen = false;
    stopGamepadKeepAlive();
    clearActiveGamepadState();
    $("remote-modal").classList.add("hidden");
    exitFullscreenQuietly();
    closeAllDropdowns();
  }

  function showPairingView() {
    $("remote-pairing-view").classList.remove("hidden");
    $("remote-portrait-view").classList.add("hidden");
    $("remote-controller-view").classList.add("hidden");
    stopGamepadKeepAlive();
    setTimeout(() => {
      const inp = $("pin-hidden-input");
      if (inp) inp.focus();
    }, 120);
  }

  function showConnectedRemoteSurface() {
    $("remote-pairing-view").classList.add("hidden");
    if (state.remoteSurfaceMode === "CONTROLLER") {
      $("remote-portrait-view").classList.add("hidden");
      $("remote-controller-view").classList.remove("hidden");
      syncGamepadDeckView();
      startGamepadKeepAlive();
    } else {
      $("remote-controller-view").classList.add("hidden");
      $("remote-portrait-view").classList.remove("hidden");
      stopGamepadKeepAlive();
      renderPinnedAppsStrip();
    }
    syncGlobalUI();
  }

  function updatePinSlots(val) {
    const clean = String(val || "").replace(/[^A-Za-z0-9]/g, "").toUpperCase().slice(0, 6);
    const inp = $("pin-hidden-input");
    if (inp && inp.value !== clean) inp.value = clean;
    document.querySelectorAll(".pin-slot").forEach((slot) => {
      const idx = parseInt(slot.getAttribute("data-slot"), 10);
      slot.classList.remove("active", "filled");
      if (idx < clean.length) {
        slot.classList.add("filled");
        slot.textContent = clean[idx];
      } else if (idx === clean.length) {
        slot.classList.add("active");
        slot.innerHTML = '<span class="pin-cursor"></span>';
      } else {
        slot.textContent = "•";
      }
    });
    const btn = $("btn-pair-connect");
    if (btn) btn.disabled = clean.length !== 6;
  }

  async function pairWithPin(pin) {
    const statusEl = $("pairing-status-msg");
    const btn = $("btn-pair-connect");
    const btnLbl = $("pair-btn-label");
    if (statusEl) statusEl.classList.add("hidden");
    if (btn) btn.disabled = true;
    if (btnLbl) btnLbl.textContent = "Approve on TV...";

    try {
      const manualIp = ($("input-manual-tv-ip") && $("input-manual-tv-ip").value.trim()) || "";
      if (manualIp && manualIp !== location.hostname) {
        showToast("On Web Companion, open via the TV's QR/IP URL");
      }
      const modeStr = state.remoteSurfaceMode === "CONTROLLER"
        ? (state.ppssppMode ? "PPSSPP" : "XBOX")
        : "REMOTE";
      const res = await apiPost("/api/pair", {
        pin: String(pin || "").trim().toUpperCase(),
        deviceId: state.deviceId,
        deviceName: state.controllerName,
        mode: modeStr
      });

      if (res.status === "SUCCESS" || res.status === "OK") {
        if (res.token) {
          state.authToken = res.token;
          localStorage.setItem("rna_web_auth_token", res.token);
        }
        applyConnectedSession(res);
        connectWebSocket();
        showConnectedRemoteSurface();
      } else if (res.status === "LOCKED_OUT") {
        showPairingError(res.error || "Too many failed attempts. Try again in 5 minutes.");
      } else if (res.status === "FULL") {
        showPairingError("Both TV controller slots are occupied.");
      } else {
        showPairingError("Pairing denied, expired, or invalid 6-character code.");
      }
    } catch (err) {
      if (err && err.status === 429) {
        showPairingError(err.message);
      } else {
        showPairingError("Unable to reach RNA. TV on local network.");
      }
    } finally {
      if (btnLbl) btnLbl.textContent = "Pair & Open Remote";
      const cur = ($("pin-hidden-input") && $("pin-hidden-input").value) || "";
      if (btn) btn.disabled = cur.length !== 6;
    }
  }

  function showPairingError(msg) {
    const el = $("pairing-status-msg");
    if (el) {
      el.textContent = msg;
      el.classList.remove("hidden");
    }
  }

  function applyConnectedSession(res) {
    state.isConnected = true;
    state.assignedSlot = res.slot || res.assignedSlot || 1;
    if (typeof res.volumePercent === "number") updateVolumeUI(res.volumePercent);
    if (Array.isArray(res.apps)) state.tvApps = res.apps;
    if (state.savedTvIp) localStorage.setItem("rna_web_tv_ip", state.savedTvIp);
    if (state.ws && state.ws.readyState === WebSocket.OPEN) {
      state.ws.send(`AUTH|${state.deviceId}|${state.assignedSlot}`);
    }
    syncGlobalUI();
    renderPinnedAppsStrip();
  }

  async function unpairFromTv() {
    closeAllDropdowns();
    try {
      await apiPost("/api/disconnect", { deviceId: state.deviceId });
    } catch (_) {}
    state.isConnected = false;
    state.assignedSlot = 0;
    state.authToken = "";
    localStorage.removeItem("rna_web_auth_token");
    if (state.ws) { try { state.ws.close(); } catch (_) {} state.ws = null; }
    syncGlobalUI();
    if (state.remoteOpen) showPairingView();
    showToast("Disconnected from TV");
  }

  // ── REMOTE COMMANDS & BEAM ──────────────────────────────────────────────────────────
  function sendRemoteCommand(cmd, arg) {
    if (!cmd) return;
    if (state.ws && state.ws.readyState === WebSocket.OPEN) {
      state.ws.send(`RM|${state.deviceId}|${cmd}|${arg || ""}`);
      return;
    }
    apiPost("/api/remote", { deviceId: state.deviceId, cmd: cmd, arg: arg || "" })
      .then((res) => {
        if (typeof res.volumePercent === "number") updateVolumeUI(res.volumePercent);
      })
      .catch(() => {});
  }

  function updateVolumeUI(pct) {
    const clamped = Math.max(0, Math.min(100, Math.round(pct)));
    state.volumePercent = clamped;
    if ($("slider-rem-volume")) $("slider-rem-volume").value = String(clamped);
    if ($("label-rem-volume")) $("label-rem-volume").textContent = `${clamped}%`;
    const iconEl = $("icon-rem-vol");
    if (iconEl) iconEl.innerHTML = clamped === 0 ? ICONS.volumeMute(19) : ICONS.volumeUp(19);
  }

  function switchRemoteSegment(idx) {
    state.activeRemoteTab = idx;
    document.querySelectorAll(".remote-seg-btn").forEach((b) => {
      b.classList.toggle("active", parseInt(b.getAttribute("data-rtab"), 10) === idx);
    });
    const panels = ["rpanel-dpad", "rpanel-touchpad", "rpanel-beam"];
    panels.forEach((id, i) => {
      const p = $(id);
      if (p) p.classList.toggle("hidden", i !== idx);
    });
  }

  async function sendBeamAction(mode) {
    const box = $("input-beam-text");
    const status = $("beam-status-msg");
    const text = (box ? box.value : "").trim();
    if (!text) {
      showToast("Paste or enter a URL or text first");
      return;
    }
    if (status) {
      status.textContent = "Sending...";
      status.classList.remove("hidden");
    }
    try {
      const res = await apiPost("/api/beam", {
        deviceId: state.deviceId,
        text: text,
        mode: mode
      });
      if (status) status.textContent = res.message || "Sent!";
    } catch (_) {
      if (status) status.textContent = "Failed to send to TV";
    }
  }

  // ── TV APPS PINNING & LAUNCH ────────────────────────────────────────────────────────
  function savePinnedApps() {
    localStorage.setItem("rna_web_pinned_apps", JSON.stringify(state.pinnedPackages));
  }

  function renderPinnedAppsStrip() {
    const emptyEl = $("tv-apps-empty-btn");
    const strip = $("tv-apps-strip");
    const editBtn = $("btn-tv-apps-edit");
    if (!strip || !emptyEl) return;

    const appMap = new Map();
    state.tvApps.forEach((a) => appMap.set(a.packageName, a));
    const pinnedObjs = state.pinnedPackages.map((pkg) => appMap.get(pkg)).filter(Boolean);

    if (editBtn) {
      editBtn.classList.toggle("hidden", pinnedObjs.length === 0);
      editBtn.textContent = state.editingTvApps ? "Done" : "Edit";
      editBtn.classList.toggle("editing", state.editingTvApps);
    }

    if (pinnedObjs.length === 0) {
      emptyEl.classList.remove("hidden");
      strip.innerHTML = "";
      return;
    }
    emptyEl.classList.add("hidden");
    strip.innerHTML = "";

    pinnedObjs.forEach((app) => {
      const tile = document.createElement("button");
      tile.type = "button";
      tile.className = "tv-app-tile";
      tile.onclick = () => {
        haptic(15);
        if (state.editingTvApps) {
          state.pinnedPackages = state.pinnedPackages.filter((p) => p !== app.packageName);
          savePinnedApps();
          if (state.pinnedPackages.length === 0) state.editingTvApps = false;
          renderPinnedAppsStrip();
        } else {
          sendRemoteCommand("LAUNCH_APP", app.packageName);
        }
      };

      const circle = document.createElement("div");
      circle.className = "tv-app-circle";
      if (app.iconBase64) {
        const img = document.createElement("img");
        img.className = "tv-app-icon";
        img.alt = app.title;
        img.src = `data:image/png;base64,${app.iconBase64}`;
        circle.appendChild(img);
      } else {
        const fb = document.createElement("div");
        fb.className = "tv-app-fallback";
        fb.textContent = (app.title || "TV").slice(0, 2).toUpperCase();
        circle.appendChild(fb);
      }

      if (state.editingTvApps) {
        const rem = document.createElement("div");
        rem.className = "tv-app-remove-badge";
        rem.innerHTML = ICONS.close(11);
        circle.appendChild(rem);
      }

      const lbl = document.createElement("div");
      lbl.className = "tv-app-title";
      lbl.textContent = app.title || app.packageName;
      tile.appendChild(circle);
      tile.appendChild(lbl);
      strip.appendChild(tile);
    });
  }

  async function openAddTvAppsModal() {
    openDialog("dlg-add-tv-apps");
    if (state.tvApps.length === 0) {
      try {
        const res = await apiGet("/api/apps");
        if (Array.isArray(res.apps)) state.tvApps = res.apps;
      } catch (_) {}
    }
    renderAddTvAppsList();
  }

  function renderAddTvAppsList() {
    const list = $("add-tv-apps-list");
    if (!list) return;
    list.innerHTML = "";
    const pinnedSet = new Set(state.pinnedPackages);

    state.tvApps.forEach((app) => {
      const isPinned = pinnedSet.has(app.packageName);
      const row = document.createElement("button");
      row.type = "button";
      row.className = "add-app-row" + (isPinned ? " pinned" : "");
      row.onclick = () => {
        haptic(15);
        if (pinnedSet.has(app.packageName)) {
          state.pinnedPackages = state.pinnedPackages.filter((p) => p !== app.packageName);
        } else {
          state.pinnedPackages = [...state.pinnedPackages, app.packageName];
        }
        savePinnedApps();
        renderAddTvAppsList();
        renderPinnedAppsStrip();
      };

      const left = document.createElement("div");
      left.style.cssText = "display:flex;align-items:center;gap:12px;min-width:0;flex:1;";
      if (app.iconBase64) {
        const img = document.createElement("img");
        img.src = `data:image/png;base64,${app.iconBase64}`;
        img.alt = "";
        img.style.cssText = "width:34px;height:34px;border-radius:10px;object-fit:cover;flex-shrink:0;";
        left.appendChild(img);
      } else {
        const fb = document.createElement("div");
        fb.className = "tv-app-fallback";
        fb.style.cssText = "width:34px;height:34px;border-radius:10px;font-size:11px;flex-shrink:0;";
        fb.textContent = (app.title || "TV").slice(0, 2).toUpperCase();
        left.appendChild(fb);
      }

      const title = document.createElement("span");
      title.style.cssText = "color:#fff;font-weight:600;font-size:14px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;";
      title.textContent = app.title || app.packageName;
      left.appendChild(title);

      const check = document.createElement("div");
      check.className = "add-app-check";
      check.innerHTML = isPinned ? ICONS.check(17) : ICONS.add(17);

      row.appendChild(left);
      row.appendChild(check);
      list.appendChild(row);
    });
  }

  // ── ADD AI API & MANAGE AI MODALS ───────────────────────────────────────────────────
  let aiModalStep = "picker";
  let fetchedGoogleModels = [];
  let fetchedSandBaseModels = [];
  let fetchedCustomModels = [];
  let selectedCustomModelIds = new Set();
  let manageAiSnapshot = null;
  let expandedAiProviders = new Set();
  let manageSingleModelMode = false;
  let pendingSandBaseWarnModelId = null;

  function setAiModalStep(step) {
    aiModalStep = step;
    const steps = {
      picker: "ai-step-picker",
      google: "ai-step-google",
      sandbase: "ai-step-sandbase",
      custom_openai: "ai-step-custom"
    };
    Object.keys(steps).forEach((k) => {
      const el = $(steps[k]);
      if (el) el.classList.toggle("hidden", k !== step);
    });
    const backBtn = $("btn-ai-back");
    if (backBtn) backBtn.classList.toggle("hidden", step === "picker");
    const titleEl = $("ai-modal-title");
    if (titleEl) {
      titleEl.textContent =
        step === "google" ? "Google" :
        step === "sandbase" ? "SandBase" :
        step === "custom_openai" ? "Custom OpenAI Endpoint" :
        "Add AI API";
    }
  }

  function openGeminiKeyModal() {
    closeAllDropdowns();
    setAiModalStep("picker");
    openDialog("dlg-api-key");
  }

  function renderCustomFetchedChecklist() {
    const host = $("custom-fetched-models-list");
    if (!host) return;
    if (!fetchedCustomModels.length) {
      host.classList.add("hidden");
      host.innerHTML = "";
      return;
    }
    host.classList.remove("hidden");
    host.innerHTML = "";
    fetchedCustomModels.forEach((mid) => {
      const row = document.createElement("label");
      row.className = "ai-check-row";
      const cb = document.createElement("input");
      cb.type = "checkbox";
      cb.checked = selectedCustomModelIds.has(mid);
      cb.onchange = () => {
        if (cb.checked) selectedCustomModelIds.add(mid);
        else selectedCustomModelIds.delete(mid);
      };
      const span = document.createElement("span");
      span.textContent = mid;
      row.appendChild(cb);
      row.appendChild(span);
      host.appendChild(row);
    });
  }

  async function fetchModelsForProvider(provider) {
    const statusId = provider === "google" ? "status-google-fetch" : provider === "sandbase" ? "status-sandbase-fetch" : "status-custom-fetch";
    const statusEl = $(statusId);
    if (statusEl) statusEl.textContent = "Fetching...";
    const body = { provider };
    if (provider === "google") body.apiKey = ($("input-google-api-key").value || "").trim();
    if (provider === "sandbase") body.apiKey = ($("input-sandbase-api-key").value || "").trim();
    if (provider === "custom_openai") {
      body.endpointUrl = ($("input-custom-openai-url").value || "").trim();
      body.apiKey = ($("input-custom-openai-key").value || "").trim();
    }
    try {
      const res = await apiPost("/api/ai-fetch-models", body);
      if (res && res.status === "OK" && Array.isArray(res.models)) {
        if (provider === "google") fetchedGoogleModels = res.models;
        if (provider === "sandbase") fetchedSandBaseModels = res.models;
        if (provider === "custom_openai") {
          fetchedCustomModels = res.models.map((m) => m.openAiModelId || m.id).filter(Boolean);
          selectedCustomModelIds = new Set(fetchedCustomModels);
          renderCustomFetchedChecklist();
        }
        if (statusEl) statusEl.textContent = `Fetched ${res.models.length} models`;
      } else {
        if (statusEl) statusEl.textContent = (res && res.message) || "Fetch failed";
      }
    } catch (_) {
      if (statusEl) statusEl.textContent = "Fetch failed";
    }
  }

  async function submitAiConfigToTv(payload, successLabel) {
    try {
      const res = await apiPost("/api/ai-config", Object.assign({ deviceId: state.deviceId }, payload));
      if (res && res.status === "ERROR") {
        showToast(res.message || "Could not save AI API");
        return;
      }
      manageAiSnapshot = res;
      state.hasGeminiKey = !!(res && res.hasGoogleKey);
      closeAllDialogs();
      showToast(successLabel);
    } catch (_) {
      showToast("Could not reach TV");
    }
  }

  async function openManageAiModal() {
    closeAllDropdowns();
    manageSingleModelMode = false;
    openDialog("dlg-manage-ai");
    try {
      manageAiSnapshot = await apiGet("/api/ai-state");
      renderManageAiModal();
    } catch (_) {
      showToast("Could not load AI state from TV");
    }
  }

  async function dispatchManageAiAction(actionObj) {
    try {
      const updated = await apiPost("/api/ai-manage", Object.assign({ deviceId: state.deviceId }, actionObj));
      if (updated && Array.isArray(updated.providers)) {
        manageAiSnapshot = updated;
        renderManageAiModal();
      }
    } catch (_) {
      showToast("Failed to update TV AI setting");
    }
  }

  function renderManageAiModal() {
    const listEl = $("manage-ai-providers-list");
    const singleBtn = $("btn-manage-single-model");
    const singleLabel = $("manage-single-model-label");
    const resetPill = $("btn-manage-single-reset");
    if (!listEl || !manageAiSnapshot) return;

    const fbDisabled = !!manageAiSnapshot.fallbackDisabled;
    const overrideId = manageAiSnapshot.singleModelOverrideId || "";
    if (singleBtn) singleBtn.classList.toggle("active", fbDisabled);
    if (singleLabel) {
      singleLabel.textContent = fbDisabled
        ? `Using Only: ${overrideId.includes(":") ? overrideId.split(":").slice(1).join(":") : overrideId}`
        : "Disable fallback chain and use only";
    }
    if (resetPill) resetPill.classList.toggle("hidden", !fbDisabled);

    listEl.innerHTML = "";
    const providers = Array.isArray(manageAiSnapshot.providers) ? manageAiSnapshot.providers : [];

    if (manageSingleModelMode) {
      providers.forEach((prov) => {
        (prov.models || []).forEach((m) => {
          const row = document.createElement("button");
          row.type = "button";
          row.className = "ai-single-model-bar" + (fbDisabled && overrideId === m.id ? " active" : "");
          row.innerHTML = `<span>${escapeHtml(m.displayName || m.id)} (${escapeHtml(prov.displayName || prov.id)})</span>`;
          row.onclick = () => {
            manageSingleModelMode = false;
            dispatchManageAiAction({ action: "set_single_model", modelId: m.id });
          };
          listEl.appendChild(row);
        });
      });
      return;
    }

    providers.forEach((prov) => {
      const card = document.createElement("div");
      card.className = "manage-prov-card" + (prov.isRecommended ? " recommended" : "");

      const row = document.createElement("div");
      row.className = "manage-prov-row";

      const info = document.createElement("div");
      info.className = "manage-prov-info";
      info.innerHTML =
        `<div class="manage-prov-title-row">` +
        `<span class="manage-prov-name">${escapeHtml(prov.displayName || prov.id)}</span>` +
        (prov.isRecommended ? `<span class="ai-rec-badge">Recommended</span>` : "") +
        `</div>` +
        `<div class="manage-prov-count">${Number(prov.enabledCount || 0)} / ${Number(prov.modelCount || 0)} enabled</div>`;
      row.appendChild(info);

      if (prov.isByo) {
        const delBtn = document.createElement("button");
        delBtn.type = "button";
        delBtn.className = "manage-del-btn";
        delBtn.setAttribute("aria-label", `Remove ${prov.displayName}`);
        delBtn.innerHTML = ICONS.trash(17);
        delBtn.onclick = () => dispatchManageAiAction({ action: "clear_provider", providerId: prov.id });
        row.appendChild(delBtn);
      }

      // Chevron expand button (NO horizontal line) placed BEFORE the master ON/OFF toggle switch
      const isExpanded = expandedAiProviders.has(prov.id);
      const chevBtn = document.createElement("button");
      chevBtn.type = "button";
      chevBtn.className = "manage-chevron-btn" + (isExpanded ? " expanded" : "");
      chevBtn.setAttribute("aria-label", isExpanded ? "Collapse models" : "Expand models");
      chevBtn.innerHTML = `<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><polyline points="9 18 15 12 9 6"></polyline></svg>`;
      chevBtn.onclick = () => {
        if (expandedAiProviders.has(prov.id)) expandedAiProviders.delete(prov.id);
        else expandedAiProviders.add(prov.id);
        renderManageAiModal();
      };
      row.appendChild(chevBtn);

      const provSwitch = document.createElement("button");
      provSwitch.type = "button";
      provSwitch.className = "manage-switch" + (prov.enabled ? " on" : "") + (prov.isRecommended ? " rec" : "");
      provSwitch.setAttribute("role", "switch");
      provSwitch.setAttribute("aria-checked", prov.enabled ? "true" : "false");
      provSwitch.onclick = () => dispatchManageAiAction({
        action: "toggle_provider",
        providerId: prov.id,
        enabled: !prov.enabled
      });
      row.appendChild(provSwitch);

      card.appendChild(row);

      if (isExpanded) {
        const panel = document.createElement("div");
        panel.className = "manage-models-panel";
        (prov.models || []).forEach((m) => {
          const mRow = document.createElement("div");
          mRow.className = "manage-model-row";
          const meta = document.createElement("div");
          meta.className = "manage-model-meta";
          meta.innerHTML =
            `<div class="manage-model-name${m.enabled ? "" : " off"}">${escapeHtml(m.displayName || m.id)}` +
            (m.isSandBaseDefault ? `<span class="manage-default-pill">Default</span>` : "") +
            `</div>` +
            `<div class="manage-model-id">${escapeHtml(m.openAiModelId || m.id)}</div>`;
          const mSwitch = document.createElement("button");
          mSwitch.type = "button";
          mSwitch.className = "manage-switch" + (m.enabled ? " on" : "") + (m.isSandBaseDefault ? " rec" : "");
          mSwitch.setAttribute("role", "switch");
          mSwitch.setAttribute("aria-checked", m.enabled ? "true" : "false");
          mSwitch.onclick = () => {
            const next = !m.enabled;
            const needsWarn = !!m.requiresRateLimitWarning ||
              (String(m.id || "").toLowerCase().startsWith("sandbase:") &&
               String(m.id || "").toLowerCase() !== "sandbase:alibaba/qwen3.7-flash");
            if (next && needsWarn) {
              pendingSandBaseWarnModelId = m.id;
              openDialog("dlg-sandbase-warning");
            } else {
              dispatchManageAiAction({ action: "toggle_model", modelId: m.id, enabled: next });
            }
          };
          mRow.appendChild(meta);
          mRow.appendChild(mSwitch);
          panel.appendChild(mRow);
        });
        card.appendChild(panel);
      }

      listEl.appendChild(card);
    });
  }

  // ── GAMEPAD CONTROLLER DECK (XBOX + PPSSPP + PSP) ───────────────────────────────────
  function syncGamepadDeckView() {
    const usePspDeck = state.ppssppMode && state.pspSimpleUi;
    const deckXb = $("deck-xbox");
    const deckPsp = $("deck-psp");
    if (deckXb) deckXb.classList.toggle("hidden", usePspDeck);
    if (deckPsp) deckPsp.classList.toggle("hidden", !usePspDeck);

    const slotNum = state.assignedSlot || 1;
    if ($("xb-mode-label")) $("xb-mode-label").textContent = (state.ppssppMode ? "PPSSPP #" : "Xbox #") + slotNum;
    if ($("psp-mode-label")) $("psp-mode-label").textContent = `PSP #${slotNum}`;

    const dot = $("xb-mode-dot");
    if (dot) {
      dot.className = "island-dot " + (state.ppssppMode ? "psp" : "emerald");
    }
    if ($("btn-xb-ppsspp")) $("btn-xb-ppsspp").classList.toggle("active", state.ppssppMode);
    if ($("btn-xb-switch-psp")) $("btn-xb-switch-psp").classList.toggle("hidden", !state.ppssppMode);

    // Relabel Xbox buttons when PPSSPP mode is enabled
    if ($("xb-lt-lbl")) $("xb-lt-lbl").textContent = state.ppssppMode ? "MENU" : "LT";
    if ($("xb-lb-lbl")) $("xb-lb-lbl").textContent = state.ppssppMode ? "L" : "LB";
    if ($("xb-rb-lbl")) $("xb-rb-lbl").textContent = state.ppssppMode ? "R" : "RB";
    if ($("xb-rt-lbl")) $("xb-rt-lbl").textContent = state.ppssppMode ? "TURBO" : "RT";
    if ($("xb-back")) $("xb-back").textContent = state.ppssppMode ? "SELECT" : "BACK";
    if ($("xb-ls-label")) $("xb-ls-label").textContent = state.ppssppMode ? "ANALOG" : "LS";
    if ($("xb-rs-label")) $("xb-rs-label").textContent = state.ppssppMode ? "C-STK" : "RS";

    if ($("xb-btn-y")) $("xb-btn-y").textContent = state.ppssppMode ? "△" : "Y";
    if ($("xb-btn-a")) $("xb-btn-a").textContent = state.ppssppMode ? "×" : "A";
    if ($("xb-btn-x")) $("xb-btn-x").textContent = state.ppssppMode ? "□" : "X";
    if ($("xb-btn-b")) $("xb-btn-b").textContent = state.ppssppMode ? "○" : "B";
  }

  function isPortraitRotatedViewport() {
    return window.innerHeight > window.innerWidth;
  }

  function toStickLocalDelta(pointerEvent, rect) {
    const cx = rect.left + rect.width / 2;
    const cy = rect.top + rect.height / 2;
    const sx = pointerEvent.clientX - cx;
    const sy = pointerEvent.clientY - cy;
    // Matches CSS @media (orientation: portrait) { transform: translate(-50%,-50%) rotate(90deg); }
    if (isPortraitRotatedViewport()) {
      return { dx: sy, dy: -sx, radius: Math.max(24, Math.min(rect.width, rect.height) * 0.42) };
    }
    return { dx: sx, dy: sy, radius: Math.max(24, Math.min(rect.width, rect.height) * 0.42) };
  }

  function curveAxisValue(rawNormalized) {
    const deadzone = 0.08;
    const sign = rawNormalized >= 0 ? 1 : -1;
    const mag = Math.abs(rawNormalized);
    if (mag <= deadzone) return 0;
    const rescaled = Math.min(1, (mag - deadzone) / (1 - deadzone));
    const curved = (0.7 * rescaled + 0.3 * rescaled * rescaled) * state.joystickSensitivity;
    return Math.max(-1, Math.min(1, sign * curved));
  }

  function sendGamepadFrameNow() {
    if (!state.isConnected) return;
    if (!state.ws || state.ws.readyState !== WebSocket.OPEN) return;
    const ltVal = (state.gpButtonsMask & (1 << BIT.LT)) ? 1.0 : 0.0;
    const rtVal = (state.gpButtonsMask & (1 << BIT.RT)) ? 1.0 : 0.0;
    const frame = [
      "GP",
      state.deviceId,
      state.assignedSlot || 1,
      state.gpButtonsMask,
      state.gpLeftX.toFixed(3),
      state.gpLeftY.toFixed(3),
      state.gpRightX.toFixed(3),
      state.gpRightY.toFixed(3),
      ltVal.toFixed(2),
      rtVal.toFixed(2),
      state.gpHatX.toFixed(1),
      state.gpHatY.toFixed(1),
      state.ppssppMode ? 1 : 0,
      (state.ppssppMode && state.proportionalPspAnalog) ? 1 : 0
    ].join("|");
    try { state.ws.send(frame); } catch (_) {}
  }

  function startGamepadKeepAlive() {
    stopGamepadKeepAlive();
    state.gpKeepAliveTimer = setInterval(() => {
      if (!state.remoteOpen || state.remoteSurfaceMode !== "CONTROLLER" || !state.isConnected) return;
      const nonNeutral = state.gpButtonsMask !== 0 ||
        Math.abs(state.gpLeftX) > 0.02 || Math.abs(state.gpLeftY) > 0.02 ||
        Math.abs(state.gpRightX) > 0.02 || Math.abs(state.gpRightY) > 0.02 ||
        state.gpHatX !== 0 || state.gpHatY !== 0;
      if (nonNeutral) sendGamepadFrameNow();
    }, 33);
  }

  function stopGamepadKeepAlive() {
    clearInterval(state.gpKeepAliveTimer);
    state.gpKeepAliveTimer = null;
  }

  function clearActiveGamepadState() {
    state.gpButtonsMask = 0;
    state.gpLeftX = 0;
    state.gpLeftY = 0;
    state.gpRightX = 0;
    state.gpRightY = 0;
    state.gpHatX = 0;
    state.gpHatY = 0;
    document.querySelectorAll(".pressed").forEach((el) => el.classList.remove("pressed"));
    sendGamepadFrameNow();
  }

  function setupAnalogWell(wellEl, capSelector, onVector) {
    if (!wellEl) return;
    let activePtrId = null;

    function updateFromEvent(e) {
      const rect = wellEl.getBoundingClientRect();
      const { dx, dy, radius } = toStickLocalDelta(e, rect);
      const dist = Math.hypot(dx, dy);
      const scale = dist > radius ? radius / dist : 1;
      const cx = dx * scale;
      const cy = dy * scale;
      const cap = wellEl.querySelector(capSelector);
      if (cap) cap.style.transform = `translate(${cx.toFixed(1)}px, ${cy.toFixed(1)}px)`;

      const normX = Math.max(-1, Math.min(1, cx / radius));
      const normY = Math.max(-1, Math.min(1, cy / radius));
      const finalDist = Math.hypot(normX, normY);
      if (finalDist < 0.08) {
        onVector(0, 0);
      } else {
        const angle = Math.atan2(normY, normX);
        const curvedMag = curveAxisValue(Math.min(1, finalDist));
        onVector(Math.cos(angle) * curvedMag, Math.sin(angle) * curvedMag);
      }
      sendGamepadFrameNow();
    }

    function resetStick() {
      activePtrId = null;
      wellEl.classList.remove("engaged");
      const cap = wellEl.querySelector(capSelector);
      if (cap) cap.style.transform = "translate(0px, 0px)";
      onVector(0, 0);
      sendGamepadFrameNow();
    }

    wellEl.addEventListener("pointerdown", (e) => {
      e.preventDefault();
      if (activePtrId !== null) return;
      activePtrId = e.pointerId;
      try { wellEl.setPointerCapture(e.pointerId); } catch (_) {}
      wellEl.classList.add("engaged");
      haptic(12);
      updateFromEvent(e);
    });
    wellEl.addEventListener("pointermove", (e) => {
      if (e.pointerId !== activePtrId) return;
      e.preventDefault();
      updateFromEvent(e);
    });
    wellEl.addEventListener("pointerup", (e) => {
      if (e.pointerId === activePtrId) resetStick();
    });
    wellEl.addEventListener("pointercancel", (e) => {
      if (e.pointerId === activePtrId) resetStick();
    });
    wellEl.addEventListener("lostpointercapture", (e) => {
      if (e.pointerId === activePtrId) resetStick();
    });
  }

  function setupSlideableDpad(wellEl) {
    if (!wellEl) return;
    let activePtrId = null;

    function updateDirs(e) {
      const rect = wellEl.getBoundingClientRect();
      const { dx, dy, radius } = toStickLocalDelta(e, rect);
      const dist = Math.hypot(dx, dy);
      const thresh = radius * 0.28;
      let up = false, down = false, left = false, right = false;
      if (dist >= thresh) {
        const deg = Math.atan2(dy, dx) * (180 / Math.PI);
        up = deg >= -150 && deg <= -30;
        down = deg >= 30 && deg <= 150;
        left = Math.abs(deg) >= 120;
        right = Math.abs(deg) <= 60;
      }

      const setBit = (bit, active) => {
        if (active) state.gpButtonsMask |= (1 << bit);
        else state.gpButtonsMask &= ~(1 << bit);
      };
      setBit(BIT.DPAD_UP, up);
      setBit(BIT.DPAD_DOWN, down);
      setBit(BIT.DPAD_LEFT, left);
      setBit(BIT.DPAD_RIGHT, right);
      state.gpHatX = (right ? 1 : 0) - (left ? 1 : 0);
      state.gpHatY = (down ? 1 : 0) - (up ? 1 : 0);

      wellEl.querySelectorAll(".dpad-cap").forEach((cap) => {
        const d = cap.getAttribute("data-dir");
        cap.classList.toggle("pressed",
          (d === "up" && up) || (d === "down" && down) || (d === "left" && left) || (d === "right" && right)
        );
      });
      sendGamepadFrameNow();
    }

    function clearDirs() {
      activePtrId = null;
      state.gpButtonsMask &= ~((1 << BIT.DPAD_UP) | (1 << BIT.DPAD_DOWN) | (1 << BIT.DPAD_LEFT) | (1 << BIT.DPAD_RIGHT));
      state.gpHatX = 0;
      state.gpHatY = 0;
      wellEl.querySelectorAll(".dpad-cap").forEach((c) => c.classList.remove("pressed"));
      sendGamepadFrameNow();
    }

    wellEl.addEventListener("pointerdown", (e) => {
      e.preventDefault();
      if (activePtrId !== null) return;
      activePtrId = e.pointerId;
      try { wellEl.setPointerCapture(e.pointerId); } catch (_) {}
      haptic(12);
      updateDirs(e);
    });
    wellEl.addEventListener("pointermove", (e) => {
      if (e.pointerId !== activePtrId) return;
      e.preventDefault();
      updateDirs(e);
    });
    wellEl.addEventListener("pointerup", (e) => {
      if (e.pointerId === activePtrId) clearDirs();
    });
    wellEl.addEventListener("pointercancel", (e) => {
      if (e.pointerId === activePtrId) clearDirs();
    });
    wellEl.addEventListener("lostpointercapture", (e) => {
      if (e.pointerId === activePtrId) clearDirs();
    });
  }

  function wireGamepadControls() {
    setupAnalogWell($("xb-stick-left"), ".stick-cap", (x, y) => {
      state.gpLeftX = x;
      state.gpLeftY = y;
    });
    setupAnalogWell($("xb-stick-right"), ".stick-cap", (x, y) => {
      state.gpRightX = x;
      state.gpRightY = y;
    });
    setupAnalogWell($("psp-analog-nub"), ".psp-knurl-cap", (x, y) => {
      state.gpLeftX = x;
      state.gpLeftY = y;
    });
    setupSlideableDpad($("xb-dpad"));
    setupSlideableDpad($("psp-dpad"));

    // All hold-able digital gamepad buttons across both Xbox and PSP decks
    document.querySelectorAll("#remote-controller-view [data-btn]").forEach((btn) => {
      const bitName = btn.getAttribute("data-btn");
      const bitIdx = BIT[bitName];
      if (bitIdx === undefined) return;
      let ptrId = null;

      const release = () => {
        if (ptrId === null) return;
        ptrId = null;
        btn.classList.remove("pressed");
        state.gpButtonsMask &= ~(1 << bitIdx);
        sendGamepadFrameNow();
      };

      btn.addEventListener("pointerdown", (e) => {
        e.preventDefault();
        ptrId = e.pointerId;
        try { btn.setPointerCapture(e.pointerId); } catch (_) {}
        btn.classList.add("pressed");
        state.gpButtonsMask |= (1 << bitIdx);
        haptic(15);
        sendGamepadFrameNow();
      });
      btn.addEventListener("pointerup", (e) => { if (e.pointerId === ptrId) release(); });
      btn.addEventListener("pointercancel", (e) => { if (e.pointerId === ptrId) release(); });
      btn.addEventListener("lostpointercapture", (e) => { if (e.pointerId === ptrId) release(); });
    });
  }

  // ── TOOLS & ADB BRIDGE WORKSPACE (1:1 MobileAdbScreen) ──────────────────────────────
  function openToolsWorkspace(initialTab) {
    state.toolsOpen = true;
    state.activeToolSubWindow = null;
    state.toolsTab = typeof initialTab === "number" ? initialTab : 0;
    $("tools-modal").classList.remove("hidden");
    renderToolsChrome();
    refreshBridgeStatus();
  }

  function closeToolsWorkspace() {
    if (state.activeToolSubWindow) {
      state.activeToolSubWindow = null;
      renderToolsChrome();
      return;
    }
    state.toolsOpen = false;
    $("tools-modal").classList.add("hidden");
  }

  function renderToolsChrome() {
    const subWin = state.activeToolSubWindow;
    $("tools-workspace").classList.toggle("hidden", !!subWin);
    $("tools-bottom-bar").classList.toggle("hidden", !!subWin);
    $("tool-subwindow").classList.toggle("hidden", !subWin);

    const statusPill = $("btn-tools-status-pill");
    const statusLbl = $("tools-status-label");
    const appsRefresh = $("btn-tools-apps-refresh");
    if (statusPill) {
      statusPill.classList.toggle("hidden", !!subWin);
      statusPill.classList.toggle("adb", !!state.bridgeStatus.tvAdbConnected);
      statusPill.classList.toggle("tv", !state.bridgeStatus.tvAdbConnected);
    }
    if (statusLbl) {
      statusLbl.textContent = state.bridgeStatus.tvAdbConnected ? "ADB READY" : "RNA TV";
    }
    if (appsRefresh) {
      appsRefresh.classList.toggle("hidden", subWin !== "APP_MANAGER");
    }

    const titleMap = {
      SEND_FILE: "Send File to TV",
      INSTALL_APK: "Install APK on TV",
      SCREENSHOT: "TV Screenshot",
      SCREEN_RECORD: "Screen Record",
      APP_MANAGER: "TV App Manager",
      ADB_REMOTE: "TV Remote",
      BACKUP_RESTORE: "Backup & Restore",
      PUSH_SYNC: "Push Link / .rna"
    };
    const tabTitles = ["Tools", "Shell & AI", "System", "ADB & Setup"];
    $("tools-topbar-title").textContent = subWin ? titleMap[subWin] : tabTitles[state.toolsTab];

    if (!subWin) {
      for (let i = 0; i < 4; i++) {
        const panel = $(`adb-tab-${i}`);
        if (panel) {
          panel.classList.toggle("active", i === state.toolsTab);
          panel.classList.toggle("hidden", i !== state.toolsTab);
        }
      }
      document.querySelectorAll(".tools-tab-btn").forEach((b) => {
        b.classList.toggle("active", parseInt(b.getAttribute("data-adb-tab"), 10) === state.toolsTab);
      });
      if (state.toolsTab === 1) renderAgentFeed();
    } else {
      ["subwin-transfer", "subwin-screenshot", "subwin-screenrec", "subwin-apps", "subwin-remote", "subwin-backup", "subwin-push"].forEach((id) => {
        $(id).classList.add("hidden");
      });
      if (subWin === "SEND_FILE" || subWin === "INSTALL_APK") {
        $("subwin-transfer").classList.remove("hidden");
        const isApk = subWin === "INSTALL_APK";
        $("transfer-icon-badge").className = "subwin-hero-icon" + (isApk ? " apk" : "");
        $("transfer-icon-badge").innerHTML = isApk ? ICONS.apk(34) : ICONS.uploadFile(34);
        $("transfer-title").textContent = isApk ? "Select an APK to Install on TV" : "Send Any File to TV Downloads";
        $("btn-pick-transfer-file").innerHTML = `${isApk ? ICONS.apk(18) : ICONS.uploadFile(18)}<span>${isApk ? "Select APK File" : "Choose File to Send"}</span>`;
        const fi = $("input-file-upload");
        if (fi) {
          fi.accept = isApk ? ".apk,application/vnd.android.package-archive" : "*/*";
          fi.value = "";
        }
        $("transfer-progress-card").classList.add("hidden");
        $("transfer-result-card").classList.add("hidden");
      } else if (subWin === "SCREENSHOT") {
        $("subwin-screenshot").classList.remove("hidden");
      } else if (subWin === "SCREEN_RECORD") {
        $("subwin-screenrec").classList.remove("hidden");
        syncRecordingUI();
      } else if (subWin === "APP_MANAGER") {
        $("subwin-apps").classList.remove("hidden");
        loadBridgeApps();
      } else if (subWin === "BACKUP_RESTORE") {
        $("subwin-backup").classList.remove("hidden");
        $("backup-status-banner").classList.add("hidden");
      } else if (subWin === "PUSH_SYNC") {
        $("subwin-push").classList.remove("hidden");
        $("push-status-banner").classList.add("hidden");
      } else if (subWin === "ADB_REMOTE") {
        $("subwin-remote").classList.remove("hidden");
      }
    }
  }

  async function refreshBridgeStatus() {
    try {
      const s = await apiGet("/api/bridge/status");
      state.bridgeStatus = s;
      const ipInput = $("input-bridge-ip");
      if (ipInput && !ipInput.value.trim()) {
        ipInput.value = s.tvAdbHost || state.savedTvIp || location.hostname;
      }
      const badge = $("adb-bridge-badge");
      if (badge) {
        badge.textContent = s.tvAdbConnected ? "CONNECTED" : "TV BRIDGE";
      }
      const discWrap = $("adb-disconnect-wrap");
      if (discWrap) discWrap.classList.toggle("hidden", !s.tvAdbConnected);
      const fb = $("bridge-status-feedback");
      if (fb) {
        if (s.message) {
          fb.textContent = s.message;
          fb.classList.remove("hidden");
        } else {
          fb.classList.add("hidden");
        }
      }
      renderToolsChrome();
    } catch (_) {}
  }

  function showAdbRequiredPrompt(msg) {
    $("dlg-adb-req-msg").textContent = msg || "This feature requires an ADB connection. Connect ADB on the 4th tab (ADB & Setup).";
    openDialog("dlg-adb-required");
  }

  function uploadFileWithProgress(file, autoInstall) {
    const progCard = $("transfer-progress-card");
    const progFill = $("transfer-progress-fill");
    const progPct = $("transfer-progress-pct");
    const progLbl = $("transfer-progress-label");
    const resCard = $("transfer-result-card");

    progCard.classList.remove("hidden");
    resCard.classList.add("hidden");
    progFill.style.width = "0%";
    progPct.textContent = "0%";
    progLbl.textContent = `Sending ${file.name}...`;

    const xhr = new XMLHttpRequest();
    const q = `fileName=${encodeURIComponent(file.name)}&autoInstall=${autoInstall ? "true" : "false"}`;
    xhr.open("POST", `/api/bridge/push-file?${q}`, true);
    if (state.authToken) {
      xhr.setRequestHeader("Authorization", `Bearer ${state.authToken}`);
    }

    xhr.upload.onprogress = (ev) => {
      if (ev.lengthComputable) {
        const pct = Math.min(100, Math.round((ev.loaded * 100) / ev.total));
        progFill.style.width = `${pct}%`;
        progPct.textContent = `${pct}%`;
      }
    };

    xhr.onload = () => {
      progCard.classList.add("hidden");
      resCard.classList.remove("hidden");
      try {
        const data = JSON.parse(xhr.responseText);
        if (data.status === "OK") {
          resCard.textContent = data.output || (autoInstall ? `Installed ${file.name}` : `Saved to TV Downloads/${file.name}`);
          resCard.style.borderColor = "rgba(166, 242, 209, 0.5)";
          resCard.style.color = "var(--emerald)";
        } else {
          resCard.textContent = data.error || "Transfer failed";
          resCard.style.borderColor = "var(--danger)";
          resCard.style.color = "var(--danger)";
        }
      } catch (_) {
        resCard.textContent = `Transfer finished (HTTP ${xhr.status})`;
      }
    };

    xhr.onerror = () => {
      progCard.classList.add("hidden");
      resCard.classList.remove("hidden");
      resCard.textContent = "Upload interrupted. Check Wi-Fi connection.";
      resCard.style.borderColor = "var(--danger)";
      resCard.style.color = "var(--danger)";
    };

    xhr.send(file);
  }

  async function captureTvScreenshot() {
    const ph = $("screenshot-placeholder");
    const sp = $("screenshot-spinner");
    const img = $("screenshot-img");
    const saveBtn = $("btn-save-shot");

    ph.classList.add("hidden");
    sp.classList.remove("hidden");
    img.classList.add("hidden");
    saveBtn.disabled = true;

    try {
      const res = await fetch("/api/bridge/screenshot", { method: "POST", headers: authHeaders() });
      if (!res.ok) {
        let msg = "Screenshot capture failed";
        try { const err = await res.json(); msg = err.error || msg; } catch (_) {}
        showToast(msg);
        ph.classList.remove("hidden");
        return;
      }
      const blob = await res.blob();
      if (state.shotObjectUrl) URL.revokeObjectURL(state.shotObjectUrl);
      state.shotObjectUrl = URL.createObjectURL(blob);
      img.src = state.shotObjectUrl;
      img.classList.remove("hidden");
      saveBtn.disabled = false;
    } catch (_) {
      showToast("Could not capture TV screenshot");
      ph.classList.remove("hidden");
    } finally {
      sp.classList.add("hidden");
    }
  }

  function formatMmSs(ms) {
    const sec = Math.max(0, Math.floor(ms / 1000));
    const m = Math.floor(sec / 60);
    const s = sec % 60;
    return `${String(m).padStart(2, "0")}:${String(s).padStart(2, "0")}`;
  }

  function syncRecordingUI() {
    const banner = $("banner-live-recording");
    const recCardTitle = $("tg-title-rec");
    const heroCircle = $("rec-hero-circle");
    const heading = $("rec-status-heading");
    const timer = $("rec-live-timer");
    const btn = $("btn-rec-toggle");
    const btnIcon = $("icon-rec-btn");
    const btnLbl = $("label-rec-btn");

    if (banner) banner.classList.toggle("hidden", !state.isRecording);
    if (recCardTitle) recCardTitle.textContent = state.isRecording ? "Stop Recording" : "Screen Record";
    if (heroCircle) {
      heroCircle.classList.toggle("recording", state.isRecording);
      heroCircle.innerHTML = ICONS.videocam(38);
    }
    if (heading) heading.textContent = state.isRecording ? "Recording TV Screen..." : "TV Screen Recording";
    if (timer) timer.classList.toggle("hidden", !state.isRecording);
    if (btn) btn.disabled = false;
    if (btnIcon) btnIcon.innerHTML = state.isRecording ? ICONS.stop(20) : ICONS.videocam(20);
    if (btnLbl) btnLbl.textContent = state.isRecording ? "Stop & Save Recording" : "Start Recording";
  }

  async function toggleScreenRecording() {
    const btn = $("btn-rec-toggle");
    const savedBanner = $("rec-saved-banner");
    if (!state.isRecording) {
      btn.disabled = true;
      if (savedBanner) savedBanner.classList.add("hidden");
      try {
        const res = await apiPost("/api/bridge/record/start", {});
        if (res.status === "OK") {
          state.isRecording = true;
          state.recStartEpochMs = Date.now();
          clearInterval(state.recTimerHandle);
          state.recTimerHandle = setInterval(() => {
            const t = formatMmSs(Date.now() - state.recStartEpochMs);
            if ($("rec-live-timer")) $("rec-live-timer").textContent = t;
            if ($("banner-rec-timer")) $("banner-rec-timer").textContent = t;
          }, 500);
          syncRecordingUI();
        } else {
          showToast(res.error || "Approve capture permission on TV");
          btn.disabled = false;
        }
      } catch (_) {
        showToast("Could not start TV recording");
        btn.disabled = false;
      }
    } else {
      btn.disabled = true;
      $("label-rec-btn").textContent = "Finalizing MP4...";
      clearInterval(state.recTimerHandle);
      state.isRecording = false;
      try {
        const res = await fetch("/api/bridge/record/stop", { method: "POST", headers: authHeaders() });
        if (!res.ok) {
          let errMsg = "Recording was empty";
          try { const j = await res.json(); errMsg = j.error || errMsg; } catch (_) {}
          showToast(errMsg);
          syncRecordingUI();
          return;
        }
        const blob = await res.blob();
        const url = URL.createObjectURL(blob);
        const a = document.createElement("a");
        const name = `RNA_TV_Record_${Date.now()}.mp4`;
        a.href = url;
        a.download = name;
        document.body.appendChild(a);
        a.click();
        document.body.removeChild(a);
        setTimeout(() => URL.revokeObjectURL(url), 10000);
        if (savedBanner) {
          savedBanner.textContent = `Saved ${name}`;
          savedBanner.classList.remove("hidden");
        }
      } catch (_) {
        showToast("Failed to retrieve recording");
      } finally {
        syncRecordingUI();
      }
    }
  }

  // ── APP MANAGER ─────────────────────────────────────────────────────────────────────
  async function loadBridgeApps() {
    const wrap = $("apps-list-wrap");
    if (wrap) wrap.innerHTML = '<div style="padding:28px;display:flex;justify-content:center;"><div class="spinner"></div></div>';
    try {
      const res = await apiGet("/api/bridge/apps");
      state.bridgeApps = Array.isArray(res.apps) ? res.apps : [];
      state.bridgeApps.sort((a, b) => (a.label || "").localeCompare(b.label || ""));
      renderBridgeAppsList();
    } catch (_) {
      if (wrap) wrap.innerHTML = '<div class="feedback-banner">Could not load TV apps.</div>';
    }
  }

  function renderBridgeAppsList() {
    const wrap = $("apps-list-wrap");
    if (!wrap) return;
    const q = state.appsSearch.trim().toLowerCase();
    const filtered = state.bridgeApps.filter((app) => {
      if (state.appFilterIdx === 1 && app.isSystem) return false;
      if (state.appFilterIdx === 2 && !app.isSystem) return false;
      if (state.appFilterIdx === 3 && app.isEnabled) return false;
      if (!q) return true;
      return (app.label || "").toLowerCase().includes(q) || (app.packageName || "").toLowerCase().includes(q);
    });

    wrap.innerHTML = "";
    if (filtered.length === 0) {
      wrap.innerHTML = '<div class="feedback-banner">No matching apps found.</div>';
      return;
    }

    filtered.forEach((app) => {
      const row = document.createElement("button");
      row.type = "button";
      row.className = "app-list-row";
      row.onclick = () => openAppActionModal(app);

      const meta = document.createElement("div");
      meta.style.cssText = "min-width:0;flex:1;";
      const t = document.createElement("div");
      t.className = "app-row-title";
      t.textContent = app.label || app.packageName;
      const p = document.createElement("div");
      p.className = "app-row-pkg";
      p.textContent = app.packageName;
      meta.appendChild(t);
      meta.appendChild(p);
      row.appendChild(meta);

      if (!app.isEnabled) {
        const b = document.createElement("span");
        b.className = "disabled-badge";
        b.textContent = "Disabled";
        row.appendChild(b);
      }
      wrap.appendChild(row);
    });
  }

  function openAppActionModal(app) {
    state.selectedAppForAction = app;
    $("dlg-app-name").textContent = app.label || app.packageName;
    $("dlg-app-pkg").textContent = app.packageName;
    const rowsWrap = $("dlg-app-action-rows");
    rowsWrap.innerHTML = "";

    const actions = [
      { key: "launch", label: "Launch", icon: ICONS.play(18), color: "var(--emerald)" },
      app.isEnabled
        ? { key: "disable", label: "Disable", icon: ICONS.block(18), color: "#F59E0B" }
        : { key: "enable", label: "Enable", icon: ICONS.check(18), color: "var(--emerald)" },
      { key: "force_stop", label: "Force Stop", icon: ICONS.stop(18), color: "var(--accent)" },
      { key: "clear_cache", label: "Clear Cache", icon: ICONS.broom(18), color: "var(--accent)" },
      { key: "uninstall", label: app.isSystem ? "Uninstall Update" : "Uninstall", icon: ICONS.trash(18), color: "var(--danger)" }
    ];

    actions.forEach((act) => {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "adb-action-row";
      btn.innerHTML = `<span style="color:${act.color}">${act.icon}</span><span>${act.label}</span>`;
      btn.onclick = async () => {
        closeAllDialogs();
        try {
          const res = await apiPost("/api/bridge/app-action", {
            packageName: app.packageName,
            action: act.key,
            isSystem: !!app.isSystem
          });
          if (res.needsAdb) {
            showAdbRequiredPrompt(res.error);
          } else if (res.status === "OK") {
            showToast(res.output || `${act.label} complete`);
            if (act.key === "disable" || act.key === "enable" || act.key === "uninstall") {
              loadBridgeApps();
            }
          } else {
            showToast(res.error || `${act.label} failed`);
          }
        } catch (_) {
          showToast("Action failed");
        }
      };
      rowsWrap.appendChild(btn);
    });

    openDialog("dlg-app-actions");
  }

  // ── SHELL & AI AGENT TAB ────────────────────────────────────────────────────────────
  function renderAgentFeed() {
    const feed = $("agent-feed");
    const newChatBtn = $("btn-agent-new-chat");
    if (!feed) return;
    if (newChatBtn) newChatBtn.classList.toggle("hidden", state.agentMessages.length === 0);
    feed.innerHTML = "";

    if (state.agentMessages.length === 0) {
      state.agentStarterPrompts.forEach((prompt) => {
        const chip = document.createElement("button");
        chip.type = "button";
        chip.className = "starter-chip";
        chip.innerHTML = `<span class="accent">${ICONS.sparkles(16)}</span><span>${escapeHtml(prompt)}</span>`;
        chip.onclick = () => runAgentPrompt(prompt);
        feed.appendChild(chip);
      });
      return;
    }

    state.agentMessages.forEach((msg) => {
      if (msg.role === "USER") {
        const wrap = document.createElement("div");
        wrap.className = "msg-user-wrap";
        const bub = document.createElement("div");
        bub.className = "msg-user-bubble";
        bub.textContent = msg.text;
        wrap.appendChild(bub);
        feed.appendChild(wrap);
      } else if (msg.role === "TOOL_EXEC") {
        const card = document.createElement("div");
        card.className = "msg-tool-card" + (msg.isError ? " err" : "");
        const cmdDiv = document.createElement("div");
        cmdDiv.className = "msg-tool-cmd";
        cmdDiv.textContent = `$ ${msg.command || ""}`;
        card.appendChild(cmdDiv);
        if (msg.commandOutput) {
          const outDiv = document.createElement("div");
          outDiv.className = "msg-tool-out";
          outDiv.textContent = msg.commandOutput;
          card.appendChild(outDiv);
        }
        feed.appendChild(card);
      } else {
        const ai = document.createElement("div");
        ai.className = "msg-ai-bubble markdown-body";
        ai.innerHTML = renderMarkdown(msg.text || "");
        feed.appendChild(ai);
      }
    });

    if (state.agentBusy) {
      const work = document.createElement("div");
      work.className = "agent-working-row";
      work.innerHTML = '<div class="spinner" style="width:16px;height:16px;border-width:2px;"></div><span>AI working...</span>';
      feed.appendChild(work);
    }

    feed.scrollTop = feed.scrollHeight;
  }

  async function runAgentPrompt(promptText) {
    const prompt = String(promptText || "").trim();
    if (!prompt || state.agentBusy) return;
    if (!state.bridgeStatus.tvAdbConnected) {
      showAdbRequiredPrompt("ADB AI Shell needs an ADB connection. Connect ADB on the 4th tab (ADB & Setup).");
      return;
    }

    const priorHistory = state.agentMessages.slice();
    state.agentMessages.push({
      id: Date.now(),
      role: "USER",
      text: prompt,
      command: "",
      commandOutput: "",
      isError: false,
      modelUsed: ""
    });
    state.agentBusy = true;
    renderAgentFeed();

    try {
      const res = await apiPost("/api/bridge/agent", {
        prompt: prompt,
        history: priorHistory
      });
      if (res.needsAdb) {
        showAdbRequiredPrompt(res.error);
      } else if (res.status === "PENDING_CONFIRMATION" && res.confirmToken && res.command) {
        if (Array.isArray(res.messages)) {
          res.messages.forEach((m) => {
            if (m.role !== "USER") state.agentMessages.push(m);
          });
        }
        const ok = window.confirm(`Allow RNA TV to run this ADB command?\n\n${res.command}`);
        const cRes = await apiPost("/api/bridge/agent/confirm", {
          confirmToken: res.confirmToken,
          approved: !!ok
        });
        state.agentMessages.push({
          id: Date.now() + 2,
          role: "TOOL_EXEC",
          text: ok ? "User approved command" : "Cancelled by user",
          command: res.command,
          commandOutput: ok ? (cRes.output || cRes.error || "(OK)") : "Command cancelled.",
          isError: !ok || cRes.status !== "OK"
        });
      } else if (Array.isArray(res.messages)) {
        res.messages.forEach((m) => {
          if (m.role !== "USER") state.agentMessages.push(m);
        });
      } else if (res.error) {
        state.agentMessages.push({
          id: Date.now() + 1,
          role: "ASSISTANT",
          text: res.error,
          isError: true
        });
      }
    } catch (_) {
      state.agentMessages.push({
        id: Date.now() + 1,
        role: "ASSISTANT",
        text: "Failed to reach RNA TV AI Agent.",
        isError: true
      });
    } finally {
      state.agentBusy = false;
      renderAgentFeed();
    }
  }

  async function runRawShell(cmd) {
    const clean = String(cmd || "").trim();
    if (!clean) return;
    if (!state.bridgeStatus.tvAdbConnected) {
      showAdbRequiredPrompt("ADB Shell requires an ADB connection on the 4th tab (ADB & Setup).");
      return;
    }
    const term = $("shell-output-box");
    state.shellOutput += `\n$ ${clean}\n`;
    if (term) {
      term.textContent = state.shellOutput;
      term.scrollTop = term.scrollHeight;
    }
    try {
      const res = await apiPost("/api/bridge/shell", { command: clean });
      if (res.needsAdb) {
        showAdbRequiredPrompt(res.error);
      } else {
        const text = (res.output || res.error || "(ok)").trim();
        state.shellOutput += `${text}\n`;
      }
    } catch (_) {
      state.shellOutput += "[error executing command]\n";
    }
    if (term) {
      term.textContent = state.shellOutput;
      term.scrollTop = term.scrollHeight;
    }
  }

  // ── DROPDOWNS & HOLD-TO-REPEAT ──────────────────────────────────────────────────────
  function closeAllDropdowns() {
    ["dropdown-remote-mode", "dropdown-remote-overflow", "dropdown-xb-mode", "dropdown-psp-mode"].forEach((id) => {
      const el = $(id);
      if (el) el.classList.add("hidden");
    });
  }

  function wireHoldRepeatButton(el, onFire) {
    if (!el) return;
    let holdTimeout = null;
    let repeatInterval = null;
    let activePtr = null;

    const stop = () => {
      activePtr = null;
      el.classList.remove("pressed");
      clearTimeout(holdTimeout);
      clearInterval(repeatInterval);
    };

    el.addEventListener("pointerdown", (e) => {
      e.preventDefault();
      activePtr = e.pointerId;
      try { el.setPointerCapture(e.pointerId); } catch (_) {}
      el.classList.add("pressed");
      haptic(14);
      onFire();
      holdTimeout = setTimeout(() => {
        repeatInterval = setInterval(() => {
          haptic(8);
          onFire();
        }, 125);
      }, 360);
    });
    el.addEventListener("pointerup", (e) => { if (e.pointerId === activePtr) stop(); });
    el.addEventListener("pointercancel", (e) => { if (e.pointerId === activePtr) stop(); });
  }

  // ── TOUCHPAD AIR-MOUSE GESTURE HANDLER ──────────────────────────────────────────────
  function wireTouchpadSurface() {
    const surface = $("touchpad-surface");
    const statusLbl = $("touchpad-status-label");
    if (!surface) return;

    const activePts = new Map();
    let totalMove = 0;
    let downTime = 0;
    let longPressFired = false;
    let longPressTimer = null;

    function wsSendTp(dx, dy, action) {
      if (state.ws && state.ws.readyState === WebSocket.OPEN) {
        state.ws.send(`TP|${state.deviceId}|${Math.round(dx)}|${Math.round(dy)}|${action}`);
      }
    }

    surface.addEventListener("pointerdown", (e) => {
      e.preventDefault();
      try { surface.setPointerCapture(e.pointerId); } catch (_) {}
      activePts.set(e.pointerId, { x: e.clientX, y: e.clientY });
      if (activePts.size === 1) {
        totalMove = 0;
        downTime = Date.now();
        longPressFired = false;
        if (statusLbl) statusLbl.textContent = "Cursor Active";
        clearTimeout(longPressTimer);
        longPressTimer = setTimeout(() => {
          if (activePts.size === 1 && totalMove < 10) {
            longPressFired = true;
            haptic(25);
            wsSendTp(0, 0, "LONG_PRESS");
            if (statusLbl) statusLbl.textContent = "Long Press Sent";
          }
        }, 500);
      } else if (activePts.size >= 2) {
        clearTimeout(longPressTimer);
        if (statusLbl) statusLbl.textContent = "Two-Finger Scroll";
      }
    });

    surface.addEventListener("pointermove", (e) => {
      if (!activePts.has(e.pointerId)) return;
      e.preventDefault();
      const prev = activePts.get(e.pointerId);
      const dx = e.clientX - prev.x;
      const dy = e.clientY - prev.y;
      activePts.set(e.pointerId, { x: e.clientX, y: e.clientY });

      if (activePts.size >= 2) {
        if (Math.abs(dy) >= 0.5) wsSendTp(0, dy * 2.0, "SCROLL_Y");
      } else {
        totalMove += Math.hypot(dx, dy);
        if (totalMove >= 10) clearTimeout(longPressTimer);
        if (Math.abs(dx) >= 0.25 || Math.abs(dy) >= 0.25) {
          wsSendTp(dx * 2.4, dy * 2.4, "MOVE");
        }
      }
    });

    const handleEnd = (e) => {
      if (!activePts.has(e.pointerId)) return;
      const countBefore = activePts.size;
      activePts.delete(e.pointerId);
      clearTimeout(longPressTimer);
      if (countBefore === 1 && activePts.size === 0) {
        if (!longPressFired && totalMove < 10 && Date.now() - downTime < 260) {
          haptic(15);
          wsSendTp(0, 0, "TAP");
        }
        if (statusLbl) statusLbl.textContent = "Touchpad Air-Mouse";
      }
    };

    surface.addEventListener("pointerup", handleEnd);
    surface.addEventListener("pointercancel", handleEnd);
  }

  // ── WIRE ALL UI EVENTS ──────────────────────────────────────────────────────────────
  function wireAllEvents() {
    // Backdrop close
    $("modal-backdrop").addEventListener("click", (e) => {
      if (e.target === $("modal-backdrop")) closeAllDialogs();
    });
    document.querySelectorAll("[data-close-modal]").forEach((b) => {
      b.addEventListener("click", closeAllDialogs);
    });
    document.addEventListener("click", (e) => {
      if (!e.target.closest(".dropdown-wrap")) closeAllDropdowns();
    });

    // Main Bottom Nav
    document.querySelectorAll(".nav-pill-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        switchMainTab(parseInt(btn.getAttribute("data-tab"), 10));
      });
    });

    // Home Tab actions
    $("btn-launch-remote").addEventListener("click", () => openRemoteModal());
    $("btn-open-tools").addEventListener("click", () => openToolsWorkspace(0));
    $("btn-home-device-action").addEventListener("click", () => {
      if (state.isConnected) {
        unpairFromTv();
      } else {
        openRenameModal("Rename Controller");
      }
    });

    // Install Tab actions
    $("btn-download-install-apk").addEventListener("click", startApkDownload);
    $("btn-cancel-apk-download").addEventListener("click", () => {
      if (state.dlAbortController) state.dlAbortController.abort();
    });
    $("btn-save-downloaded-apk").addEventListener("click", triggerApkBlobDownload);
    $("btn-notes-more").addEventListener("click", () => {
      if (!state.installInfo) loadInstallInfo(false);
      openDialog("dlg-changelog");
    });
    $("btn-notes-refresh").addEventListener("click", async () => {
      showToast("Refreshing release notes...");
      await loadInstallInfo(true);
    });

    // Settings Tab actions
    $("row-setting-rename").addEventListener("click", () => openRenameModal("Controller Name"));
    $("btn-pairing-rename").addEventListener("click", () => openRenameModal("Controller Name"));
    $("btn-remote-name-pill").addEventListener("click", () => openRenameModal("Controller Name"));
    $("xb-name-badge").addEventListener("click", () => openRenameModal("Controller Name"));

    $("btn-rename-save").addEventListener("click", async () => {
      const val = ($("input-rename-value").value || "").trim().slice(0, 24);
      if (!val) return;
      state.controllerName = val;
      localStorage.setItem("rna_web_name", val);
      closeAllDialogs();
      syncGlobalUI();
      if (state.isConnected) {
        const modeStr = state.remoteSurfaceMode === "CONTROLLER"
          ? (state.ppssppMode ? "PPSSPP" : "XBOX")
          : "REMOTE";
        apiPost("/api/controller/info", {
          deviceId: state.deviceId,
          deviceName: state.controllerName,
          mode: modeStr
        }).catch(() => {});
      }
    });

    $("row-setting-ppsspp").addEventListener("click", () => {
      state.ppssppDefault = !state.ppssppDefault;
      localStorage.setItem("rna_web_ppsspp_default", state.ppssppDefault ? "1" : "0");
      state.ppssppMode = state.ppssppDefault;
      syncGlobalUI();
      syncGamepadDeckView();
    });

    $("row-setting-psp-simple").addEventListener("click", () => {
      state.pspSimpleUi = !state.pspSimpleUi;
      localStorage.setItem("rna_web_psp_simple", state.pspSimpleUi ? "1" : "0");
      syncGlobalUI();
      syncGamepadDeckView();
    });

    $("row-setting-psp-prop").addEventListener("click", () => {
      state.proportionalPspAnalog = !state.proportionalPspAnalog;
      localStorage.setItem("rna_web_psp_prop", state.proportionalPspAnalog ? "1" : "0");
      syncGlobalUI();
    });

    $("slider-sensitivity").addEventListener("input", (e) => {
      state.joystickSensitivity = parseFloat(e.target.value) || 1.0;
      localStorage.setItem("rna_web_sens", state.joystickSensitivity.toFixed(1));
      syncGlobalUI();
    });

    $("btn-sens-reset").addEventListener("click", () => {
      state.joystickSensitivity = 1.0;
      localStorage.setItem("rna_web_sens", "1.0");
      syncGlobalUI();
    });

    $("row-setting-forget-tv").addEventListener("click", () => {
      unpairFromTv();
      state.savedTvIp = "";
      localStorage.removeItem("rna_web_tv_ip");
      syncGlobalUI();
      showToast("Saved TV cleared");
    });

    $("row-setting-font").addEventListener("click", () => {
      renderFontPickerList();
      openDialog("dlg-font-picker");
    });

    $("row-setting-perf").addEventListener("click", () => {
      state.perfMode = !state.perfMode;
      localStorage.setItem("rna_web_perf", state.perfMode ? "1" : "0");
      syncGlobalUI();
      apiPost("/api/tv-settings", { perfMode: state.perfMode }).catch(() => {});
    });

    $("row-setting-reminders").addEventListener("click", () => {
      state.updateReminders = !state.updateReminders;
      localStorage.setItem("rna_web_reminders", state.updateReminders ? "1" : "0");
      syncGlobalUI();
    });

    $("row-setting-theme").addEventListener("click", () => {
      applyTheme(!state.isDarkTheme);
    });

    const aboutRow = $("row-setting-about");
    if (aboutRow) {
      aboutRow.addEventListener("click", () => {
        openDialog("dlg-about");
      });
    }

    // Pairing Screen
    $("btn-close-pairing").addEventListener("click", closeRemoteModal);
    $("pin-boxes-trigger").addEventListener("click", () => $("pin-hidden-input").focus());
    $("pin-hidden-input").addEventListener("input", (e) => updatePinSlots(e.target.value));
    $("pin-hidden-input").addEventListener("keydown", (e) => {
      if (e.key === "Enter" && $("pin-hidden-input").value.length === 4) {
        pairWithPin($("pin-hidden-input").value);
      }
    });
    $("btn-toggle-manual-ip").addEventListener("click", () => {
      $("manual-ip-box").classList.toggle("hidden");
    });
    $("btn-pair-connect").addEventListener("click", () => {
      const pin = ($("pin-hidden-input").value || "").replace(/\D/g, "");
      if (pin.length === 4) pairWithPin(pin);
    });

    // Remote Portrait Controls
    $("btn-close-remote-portrait").addEventListener("click", closeRemoteModal);
    $("btn-remote-mode-dropdown").addEventListener("click", (e) => {
      e.stopPropagation();
      $("dropdown-remote-overflow").classList.add("hidden");
      $("dropdown-remote-mode").classList.toggle("hidden");
    });
    $("btn-remote-overflow").addEventListener("click", (e) => {
      e.stopPropagation();
      $("dropdown-remote-mode").classList.add("hidden");
      $("dropdown-remote-overflow").classList.toggle("hidden");
    });

    document.querySelectorAll("#dropdown-remote-mode [data-mode]").forEach((b) => {
      b.addEventListener("click", () => {
        const m = b.getAttribute("data-mode");
        closeAllDropdowns();
        if (m === "API_KEY") {
          openGeminiKeyModal();
        } else {
          state.remoteSurfaceMode = m;
          showConnectedRemoteSurface();
        }
      });
    });

    $("ov-rename-btn").addEventListener("click", () => {
      closeAllDropdowns();
      openRenameModal("Rename Controller");
    });
    $("ov-apikey-btn").addEventListener("click", openGeminiKeyModal);
    $("ov-unpair-btn").addEventListener("click", unpairFromTv);

    document.querySelectorAll(".remote-seg-btn").forEach((b) => {
      b.addEventListener("click", () => {
        haptic(10);
        switchRemoteSegment(parseInt(b.getAttribute("data-rtab"), 10));
      });
    });

    // D-Pad hold-to-repeat + OK
    document.querySelectorAll(".dpad-dir").forEach((btn) => {
      const cmd = btn.getAttribute("data-dpad");
      wireHoldRepeatButton(btn, () => sendRemoteCommand(cmd));
    });
    wireHoldRepeatButton($("btn-dpad-ok"), () => sendRemoteCommand("DPAD_OK"));

    // Touchpad
    wireTouchpadSurface();
    $("btn-tp-click").addEventListener("click", () => {
      haptic(15);
      if (state.ws && state.ws.readyState === WebSocket.OPEN) {
        state.ws.send(`TP|${state.deviceId}|0|0|TAP`);
      }
    });
    $("btn-tp-hold").addEventListener("click", () => {
      haptic(25);
      if (state.ws && state.ws.readyState === WebSocket.OPEN) {
        state.ws.send(`TP|${state.deviceId}|0|0|LONG_PRESS`);
      }
    });
    $("btn-tp-hide").addEventListener("click", () => {
      if (state.ws && state.ws.readyState === WebSocket.OPEN) {
        state.ws.send(`TP|${state.deviceId}|0|0|HIDE`);
      }
    });

    // Clip Beam
    $("btn-beam-paste").addEventListener("click", async () => {
      try {
        if (navigator.clipboard && navigator.clipboard.readText) {
          const txt = await navigator.clipboard.readText();
          if (txt) $("input-beam-text").value = txt;
          else showToast("Clipboard is empty");
        } else {
          showToast("Tap box and paste from keyboard");
        }
      } catch (_) {
        showToast("Tap box and paste from keyboard");
      }
    });
    document.querySelectorAll(".beam-action-btn[data-beam]").forEach((btn) => {
      btn.addEventListener("click", () => sendBeamAction(btn.getAttribute("data-beam")));
    });

    // Nav Pills, Volume, Utility Dock
    $("btn-rem-back").addEventListener("click", () => { haptic(15); sendRemoteCommand("BACK"); });
    $("btn-rem-home").addEventListener("click", () => { haptic(15); sendRemoteCommand("HOME"); });
    $("btn-rem-type").addEventListener("click", () => {
      $("input-tv-keyboard").value = "";
      openDialog("dlg-tv-keyboard");
      setTimeout(() => $("input-tv-keyboard").focus(), 100);
    });
    $("btn-tv-kbd-send").addEventListener("click", async () => {
      const txt = ($("input-tv-keyboard").value || "").trim();
      if (!txt) return;
      try {
        await apiPost("/api/text", { deviceId: state.deviceId, text: txt });
        closeAllDialogs();
        showToast("Sent to TV");
      } catch (_) {
        showToast("Could not send text");
      }
    });

    $("btn-rem-mic").addEventListener("click", openVoiceDictation);
    $("btn-mic-send").addEventListener("click", async () => {
      const txt = ($("input-mic-text").value || "").trim();
      if (!txt) return;
      await apiPost("/api/text", { deviceId: state.deviceId, text: txt }).catch(() => {});
      closeAllDialogs();
      showToast("Voice text sent to TV");
    });

    $("btn-rem-mute").addEventListener("click", () => sendRemoteCommand("MUTE"));
    $("slider-rem-volume").addEventListener("input", (e) => {
      const v = parseInt(e.target.value, 10);
      updateVolumeUI(v);
      sendRemoteCommand("VOL_SET", String(v));
    });

    $("btn-dock-recents").addEventListener("click", () => { haptic(15); sendRemoteCommand("RECENT_APPS"); });
    $("btn-dock-taskbar").addEventListener("click", () => { haptic(15); sendRemoteCommand("TASKBAR"); });
    $("btn-dock-ai").addEventListener("click", () => { haptic(15); sendRemoteCommand("RNA_AI_BAR"); });
    $("btn-dock-find").addEventListener("click", async () => {
      haptic(25);
      await apiPost("/api/find-tv", { deviceId: state.deviceId }).catch(() => {});
      showToast("Ringing RNA. TV...");
    });

    // TV Apps dock
    $("btn-tv-apps-add").addEventListener("click", openAddTvAppsModal);
    $("tv-apps-empty-btn").addEventListener("click", openAddTvAppsModal);
    $("btn-tv-apps-edit").addEventListener("click", () => {
      state.editingTvApps = !state.editingTvApps;
      renderPinnedAppsStrip();
    });

    // Gamepad Chrome & Actions
    wireGamepadControls();
    $("btn-xb-mode-dd").addEventListener("click", (e) => {
      e.stopPropagation();
      $("dropdown-xb-mode").classList.toggle("hidden");
    });
    document.querySelectorAll("#dropdown-xb-mode [data-gp-action]").forEach((b) => {
      b.addEventListener("click", () => {
        const act = b.getAttribute("data-gp-action");
        closeAllDropdowns();
        if (act === "REMOTE") {
          state.remoteSurfaceMode = "REMOTE";
          showConnectedRemoteSurface();
        } else if (act === "API_KEY") {
          openGeminiKeyModal();
        }
      });
    });

    $("btn-xb-ppsspp").addEventListener("click", () => {
      if (!state.ppssppMode) {
        state.ppssppMode = true;
        syncGamepadDeckView();
        if (!state.pspSimpleUi) openDialog("dlg-switch-psp");
      } else {
        state.ppssppMode = false;
        syncGamepadDeckView();
      }
    });
    $("btn-xb-switch-psp").addEventListener("click", () => {
      state.pspSimpleUi = true;
      localStorage.setItem("rna_web_psp_simple", "1");
      syncGlobalUI();
      syncGamepadDeckView();
    });
    $("btn-keep-xbox").addEventListener("click", closeAllDialogs);
    $("btn-switch-psp-yes").addEventListener("click", () => {
      state.pspSimpleUi = true;
      localStorage.setItem("rna_web_psp_simple", "1");
      closeAllDialogs();
      syncGlobalUI();
      syncGamepadDeckView();
    });
    if ($("btn-remote-fullscreen")) $("btn-remote-fullscreen").addEventListener("click", toggleControllerFullscreen);
    if ($("btn-xb-fullscreen")) $("btn-xb-fullscreen").addEventListener("click", toggleControllerFullscreen);
    if ($("btn-psp-fullscreen")) $("btn-psp-fullscreen").addEventListener("click", toggleControllerFullscreen);
    ["fullscreenchange", "webkitfullscreenchange", "mozfullscreenchange", "MSFullscreenChange"].forEach((evt) => {
      document.addEventListener(evt, syncFullscreenButtons);
    });
    $("btn-xb-unpair").addEventListener("click", unpairFromTv);
    $("btn-xb-close").addEventListener("click", closeRemoteModal);

    // PSP Island
    $("btn-psp-mode-dd").addEventListener("click", (e) => {
      e.stopPropagation();
      $("dropdown-psp-mode").classList.toggle("hidden");
    });
    document.querySelectorAll("#dropdown-psp-mode [data-psp-action]").forEach((b) => {
      b.addEventListener("click", () => {
        const act = b.getAttribute("data-psp-action");
        closeAllDropdowns();
        if (act === "REMOTE") {
          state.remoteSurfaceMode = "REMOTE";
          showConnectedRemoteSurface();
        } else if (act === "XBOX") {
          state.ppssppMode = false;
          state.pspSimpleUi = false;
          syncGlobalUI();
          syncGamepadDeckView();
        } else if (act === "API_KEY") {
          openGeminiKeyModal();
        }
      });
    });
    $("btn-psp-to-xbox").addEventListener("click", () => {
      state.ppssppMode = false;
      state.pspSimpleUi = false;
      syncGlobalUI();
      syncGamepadDeckView();
    });
    $("btn-psp-unpair").addEventListener("click", unpairFromTv);
    $("btn-psp-close").addEventListener("click", closeRemoteModal);

    // Multi-Provider Add AI API Modal buttons
    $("btn-ai-back").addEventListener("click", () => setAiModalStep("picker"));
    document.querySelectorAll("[data-ai-pick]").forEach((btn) => {
      btn.addEventListener("click", () => setAiModalStep(btn.getAttribute("data-ai-pick")));
    });
    $("btn-fetch-google-models").addEventListener("click", () => fetchModelsForProvider("google"));
    $("btn-fetch-sandbase-models").addEventListener("click", () => fetchModelsForProvider("sandbase"));
    $("btn-fetch-custom-models").addEventListener("click", () => fetchModelsForProvider("custom_openai"));
    $("btn-remove-google").addEventListener("click", () => submitAiConfigToTv({ provider: "google", apiKey: "" }, "Google removed from TV"));
    $("btn-save-google").addEventListener("click", () => {
      const key = ($("input-google-api-key").value || "").trim();
      if (!key) return showToast("Enter your Google API key first");
      submitAiConfigToTv({ provider: "google", apiKey: key, models: fetchedGoogleModels }, "Google sent to TV");
    });
    $("btn-remove-sandbase").addEventListener("click", () => submitAiConfigToTv({ provider: "sandbase", apiKey: "" }, "SandBase removed from TV"));
    $("btn-save-sandbase").addEventListener("click", () => {
      const key = ($("input-sandbase-api-key").value || "").trim();
      if (!key) return showToast("Enter your SandBase API key first");
      submitAiConfigToTv({ provider: "sandbase", apiKey: key, models: fetchedSandBaseModels }, "SandBase sent to TV");
    });
    $("btn-remove-custom").addEventListener("click", () => submitAiConfigToTv({ provider: "custom_openai", endpointUrl: "", apiKey: "", modelIds: [] }, "Custom endpoint removed"));
    $("btn-save-custom").addEventListener("click", () => {
      const url = ($("input-custom-openai-url").value || "").trim();
      const key = ($("input-custom-openai-key").value || "").trim();
      const manual = ($("input-custom-manual-models").value || "").split(/[,\n]+/).map((s) => s.trim()).filter(Boolean);
      const modelIds = Array.from(new Set(Array.from(selectedCustomModelIds).concat(manual)));
      if (!url) return showToast("Enter an endpoint URL");
      if (!modelIds.length) return showToast("Fetch or enter at least one model");
      submitAiConfigToTv({ provider: "custom_openai", endpointUrl: url, apiKey: key, modelIds }, "Custom endpoint sent to TV");
    });

    // Manage AI Modal buttons
    $("btn-manage-open-add").addEventListener("click", openGeminiKeyModal);
    $("btn-manage-single-model").addEventListener("click", () => {
      manageSingleModelMode = !manageSingleModelMode;
      renderManageAiModal();
    });
    $("btn-manage-single-reset").addEventListener("click", (e) => {
      e.stopPropagation();
      manageSingleModelMode = false;
      dispatchManageAiAction({ action: "set_single_model", modelId: "" });
    });

    // SandBase Rate Limit Warning Modal buttons
    $("btn-sb-warn-cancel").addEventListener("click", () => {
      pendingSandBaseWarnModelId = null;
      openDialog("dlg-manage-ai");
    });
    $("btn-sb-warn-confirm").addEventListener("click", () => {
      const mid = pendingSandBaseWarnModelId;
      pendingSandBaseWarnModelId = null;
      openDialog("dlg-manage-ai");
      if (mid) dispatchManageAiAction({ action: "toggle_model", modelId: mid, enabled: true });
    });

    // Find My Phone alarm
    $("btn-stop-find-alarm").addEventListener("click", () => {
      stopFindAlarmSound();
      closeAllDialogs();
    });

    // ── TOOLS WORKSPACE EVENTS ────────────────────────────────────────────────────────
    $("btn-tools-back").addEventListener("click", closeToolsWorkspace);
    $("btn-tools-status-pill").addEventListener("click", () => {
      state.activeToolSubWindow = null;
      state.toolsTab = 3;
      renderToolsChrome();
    });
    $("btn-tools-apps-refresh").addEventListener("click", loadBridgeApps);

    document.querySelectorAll(".tools-tab-btn").forEach((b) => {
      b.addEventListener("click", () => {
        state.toolsTab = parseInt(b.getAttribute("data-adb-tab"), 10);
        renderToolsChrome();
      });
    });

    $("banner-live-recording").addEventListener("click", () => {
      state.activeToolSubWindow = "SCREEN_RECORD";
      renderToolsChrome();
    });

    document.querySelectorAll(".tool-grid-card").forEach((card) => {
      card.addEventListener("click", () => {
        const t = card.getAttribute("data-tool");
        if (t === "MANAGE_AI") {
          openManageAiModal();
          return;
        }
        if (t === "ADD_AI_API") {
          openGeminiKeyModal();
          return;
        }
        state.activeToolSubWindow = t;
        renderToolsChrome();
      });
    });

    // Send File / Install APK
    $("btn-pick-transfer-file").addEventListener("click", () => $("input-file-upload").click());
    $("input-file-upload").addEventListener("change", (e) => {
      const f = e.target.files && e.target.files[0];
      if (!f) return;
      uploadFileWithProgress(f, state.activeToolSubWindow === "INSTALL_APK");
    });

    // Backup & Restore (.data)
    $("btn-backup-export").addEventListener("click", async () => {
      const exclude = $("chk-backup-exclude-keys").checked ? "1" : "0";
      const banner = $("backup-status-banner");
      banner.classList.remove("hidden");
      banner.textContent = "Creating .data backup...";
      try {
        const confirmParam = exclude === "0" ? "&confirmIncludeKeys=1" : "";
        const res = await fetch(`/api/bridge/backup/export?excludeKeys=${exclude}${confirmParam}`, { headers: authHeaders() });
        if (!res.ok) throw new Error("Export failed");
        const blob = await res.blob();
        const cd = res.headers.get("Content-Disposition") || "";
        const m = cd.match(/filename="([^"]+)"/);
        const name = m ? m[1] : `RNA_TV_Backup_${Date.now()}.data`;
        const a = document.createElement("a");
        a.href = URL.createObjectURL(blob);
        a.download = name;
        document.body.appendChild(a);
        a.click();
        document.body.removeChild(a);
        setTimeout(() => URL.revokeObjectURL(a.href), 5000);
        banner.textContent = `Downloaded ${name}`;
      } catch (err) {
        banner.textContent = err.message || "Backup failed";
      }
    });
    $("btn-backup-import").addEventListener("click", () => $("input-backup-import").click());
    $("input-backup-import").addEventListener("change", async (e) => {
      const f = e.target.files && e.target.files[0];
      e.target.value = "";
      if (!f) return;
      const banner = $("backup-status-banner");
      banner.classList.remove("hidden");
      banner.textContent = `Restoring ${f.name}...`;
      try {
        const res = await fetch("/api/bridge/backup/import", {
          method: "POST",
          headers: authHeaders({ "Content-Type": "application/octet-stream" }),
          body: f
        });
        const data = await res.json();
        banner.textContent = data.message || data.error || "Done";
      } catch (err) {
        banner.textContent = err.message || "Restore failed";
      }
    });

    // Push Link / .rna Bundle
    $("btn-push-bookmark").addEventListener("click", async () => {
      const url = ($("input-push-url").value || "").trim();
      const title = ($("input-push-title").value || "").trim();
      const banner = $("push-status-banner");
      banner.classList.remove("hidden");
      if (!/^https?:\/\//i.test(url)) {
        banner.textContent = "Enter a valid http(s) URL";
        return;
      }
      banner.textContent = "Sending to TV...";
      try {
        const res = await fetch("/api/bridge/push-bookmark", {
          method: "POST",
          headers: authHeaders({ "Content-Type": "application/json" }),
          body: JSON.stringify({ url, title })
        });
        const data = await res.json();
        banner.textContent = data.message || data.error || "Sent to TV";
        if (data.status === "OK") {
          $("input-push-url").value = "";
          $("input-push-title").value = "";
        }
      } catch (err) {
        banner.textContent = err.message || "Push failed";
      }
    });
    $("btn-push-rna").addEventListener("click", () => $("input-push-rna").click());
    $("input-push-rna").addEventListener("change", async (e) => {
      const f = e.target.files && e.target.files[0];
      e.target.value = "";
      if (!f) return;
      const banner = $("push-status-banner");
      banner.classList.remove("hidden");
      banner.textContent = `Installing ${f.name}...`;
      try {
        const res = await fetch("/api/bridge/push-rna-bundle", {
          method: "POST",
          headers: authHeaders({ "Content-Type": "application/octet-stream" }),
          body: f
        });
        const data = await res.json();
        banner.textContent = data.status === "OK" ? `Installed ${data.appName || f.name}` : (data.error || "Install failed");
      } catch (err) {
        banner.textContent = err.message || "Install failed";
      }
    });

    // Screenshot & Record
    $("btn-capture-shot").addEventListener("click", captureTvScreenshot);
    $("btn-save-shot").addEventListener("click", () => {
      if (!state.shotObjectUrl) return;
      const a = document.createElement("a");
      a.href = state.shotObjectUrl;
      a.download = `RNA_TV_${Date.now()}.png`;
      document.body.appendChild(a);
      a.click();
      document.body.removeChild(a);
      showToast("Saved TV Screenshot");
    });
    $("btn-rec-toggle").addEventListener("click", toggleScreenRecording);

    // App Manager
    $("input-apps-search").addEventListener("input", (e) => {
      state.appsSearch = e.target.value || "";
      renderBridgeAppsList();
    });
    document.querySelectorAll(".filter-pill[data-appfilter]").forEach((pill) => {
      pill.addEventListener("click", () => {
        state.appFilterIdx = parseInt(pill.getAttribute("data-appfilter"), 10);
        document.querySelectorAll(".filter-pill[data-appfilter]").forEach((p) => {
          p.classList.toggle("active", p === pill);
        });
        renderBridgeAppsList();
      });
    });

    // Subwin Quick Remote (optional ADB or RNA TV remote)
    document.querySelectorAll("#subwin-remote [data-remcmd]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        haptic(14);
        const remCmd = btn.getAttribute("data-remcmd");
        const adbKey = btn.getAttribute("data-adbkey");
        if (state.useAdbForRemote && adbKey) {
          if (!state.bridgeStatus.tvAdbConnected) {
            showAdbRequiredPrompt("Use ADB for TV Remote is enabled. Connect ADB on the 4th tab.");
          } else {
            await apiPost("/api/bridge/shell", { command: `input keyevent ${adbKey}` }).catch(() => {});
          }
        } else if (remCmd) {
          sendRemoteCommand(remCmd);
        }
      });
    });
    $("btn-adb-remote-send").addEventListener("click", async () => {
      const inp = $("input-adb-remote-text");
      const txt = (inp.value || "").trim();
      if (!txt) return;
      if (state.useAdbForRemote && state.bridgeStatus.tvAdbConnected) {
        const escaped = txt.replace(/ /g, "%s").replace(/["'\\$`]/g, "");
        await apiPost("/api/bridge/shell", { command: `input text "${escaped}"` }).catch(() => {});
      } else {
        await apiPost("/api/text", { deviceId: state.deviceId, text: txt }).catch(() => {});
      }
      inp.value = "";
      showToast("Text sent to TV");
    });

    // Shell & AI tab
    $("btn-submode-ai").addEventListener("click", () => {
      state.shellSubMode = 0;
      $("btn-submode-ai").classList.add("active");
      $("btn-submode-shell").classList.remove("active");
      $("subpanel-agent").classList.remove("hidden");
      $("subpanel-shell").classList.add("hidden");
      renderAgentFeed();
    });
    $("btn-submode-shell").addEventListener("click", () => {
      state.shellSubMode = 1;
      $("btn-submode-shell").classList.add("active");
      $("btn-submode-ai").classList.remove("active");
      $("subpanel-shell").classList.remove("hidden");
      $("subpanel-agent").classList.add("hidden");
      if ($("btn-agent-new-chat")) $("btn-agent-new-chat").classList.add("hidden");
    });
    $("btn-agent-new-chat").addEventListener("click", () => {
      state.agentMessages = [];
      renderAgentFeed();
    });
    $("btn-agent-scroll-up").addEventListener("click", () => {
      $("agent-feed").scrollBy({ top: -220, behavior: "smooth" });
    });
    $("btn-agent-scroll-down").addEventListener("click", () => {
      $("agent-feed").scrollBy({ top: 220, behavior: "smooth" });
    });
    $("btn-shell-scroll-up").addEventListener("click", () => {
      $("shell-output-box").scrollBy({ top: -220, behavior: "smooth" });
    });
    $("btn-shell-scroll-down").addEventListener("click", () => {
      $("shell-output-box").scrollBy({ top: 220, behavior: "smooth" });
    });

    $("input-agent-prompt").addEventListener("input", (e) => {
      $("btn-send-agent").classList.toggle("active", !!(e.target.value || "").trim());
    });
    $("input-agent-prompt").addEventListener("keydown", (e) => {
      if (e.key === "Enter") {
        const v = $("input-agent-prompt").value;
        $("input-agent-prompt").value = "";
        $("btn-send-agent").classList.remove("active");
        runAgentPrompt(v);
      }
    });
    $("btn-send-agent").addEventListener("click", () => {
      const v = $("input-agent-prompt").value;
      $("input-agent-prompt").value = "";
      $("btn-send-agent").classList.remove("active");
      runAgentPrompt(v);
    });

    document.querySelectorAll(".preset-chip[data-cmd]").forEach((chip) => {
      chip.addEventListener("click", () => runRawShell(chip.getAttribute("data-cmd")));
    });
    $("input-shell-cmd").addEventListener("keydown", (e) => {
      if (e.key === "Enter") {
        const v = $("input-shell-cmd").value;
        $("input-shell-cmd").value = "";
        runRawShell(v);
      }
    });
    $("btn-run-shell").addEventListener("click", () => {
      const v = $("input-shell-cmd").value;
      $("input-shell-cmd").value = "";
      runRawShell(v);
    });

    // System tab actions
    document.querySelectorAll("[data-syscmd]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        if (!state.bridgeStatus.tvAdbConnected) {
          showAdbRequiredPrompt("System commands require an ADB connection on the 4th tab (ADB & Setup).");
          return;
        }
        const cmd = btn.getAttribute("data-syscmd");
        const lbl = btn.getAttribute("data-syslbl") || "Command";
        try {
          const res = await apiPost("/api/bridge/shell", { command: cmd });
          if (res.needsAdb) showAdbRequiredPrompt(res.error);
          else if (res.status === "OK") showToast(`${lbl} applied`);
          else showToast(res.error || `${lbl} failed`);
        } catch (_) {
          showToast("Command failed");
        }
      });
    });

    $("btn-sys-reboot").addEventListener("click", () => {
      if (!state.bridgeStatus.tvAdbConnected) {
        showAdbRequiredPrompt("Reboot TV requires an ADB connection on the 4th tab (ADB & Setup).");
        return;
      }
      openDialog("dlg-reboot-confirm");
    });
    $("btn-confirm-reboot").addEventListener("click", async () => {
      closeAllDialogs();
      await apiPost("/api/bridge/shell", { command: "svc power reboot || reboot" }).catch(() => {});
      showToast("Rebooting TV...");
    });

    // ADB & Setup tab (Tab 3 — TV Bridge only)
    $("btn-bridge-connect").addEventListener("click", async () => {
      const btn = $("btn-bridge-connect");
      const lbl = $("label-bridge-connect");
      btn.disabled = true;
      lbl.textContent = "Connecting ADB...";
      try {
        const res = await apiPost("/api/bridge/connect", {});
        state.bridgeStatus = res;
        if (res.tvAdbConnected) {
          showToast("ADB Bridge connected!");
        } else {
          showToast(res.connectError || res.message || "Enable Wireless Debugging on TV");
        }
      } catch (_) {
        showToast("Could not connect TV ADB Bridge");
      } finally {
        btn.disabled = false;
        lbl.textContent = "Connect ADB";
        refreshBridgeStatus();
      }
    });

    $("btn-bridge-disconnect").addEventListener("click", async () => {
      await apiPost("/api/bridge/disconnect", {}).catch(() => {});
      refreshBridgeStatus();
      showToast("ADB disconnected");
    });

    $("row-adb-remote-toggle").addEventListener("click", () => {
      state.useAdbForRemote = !state.useAdbForRemote;
      localStorage.setItem("rna_web_adb_remote", state.useAdbForRemote ? "1" : "0");
      syncGlobalUI();
    });

    $("btn-toggle-setup-guide").addEventListener("click", () => {
      $("adb-setup-guide-card").classList.toggle("hidden");
    });

    $("btn-open-adb-tab4").addEventListener("click", () => {
      closeAllDialogs();
      state.activeToolSubWindow = null;
      state.toolsTab = 3;
      renderToolsChrome();
    });
  }

  function openRenameModal(title) {
    $("dlg-rename-title").textContent = title || "Controller Name";
    $("input-rename-value").value = state.controllerName;
    openDialog("dlg-rename");
    setTimeout(() => $("input-rename-value").focus(), 90);
  }

  function renderFontPickerList() {
    const list = $("font-picker-list");
    if (!list) return;
    list.innerHTML = "";
    state.fonts.forEach((f) => {
      const sel = f.id === state.fontId;
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "font-opt-row" + (sel ? " selected" : "");

      const lbl = document.createElement("span");
      lbl.textContent = f.name;
      btn.appendChild(lbl);

      if (sel) {
        const chk = document.createElement("div");
        chk.className = "font-check-circle";
        chk.innerHTML = ICONS.check(15);
        btn.appendChild(chk);
      }
      btn.onclick = () => {
        applyFont(f.id, true);
        renderFontPickerList();
      };
      list.appendChild(btn);
    });
  }

  function openVoiceDictation() {
    $("input-mic-text").value = "";
    openDialog("dlg-mic-input");
    const SpeechRec = window.SpeechRecognition || window.webkitSpeechRecognition;
    if (SpeechRec) {
      try {
        const rec = new SpeechRec();
        rec.lang = navigator.language || "en-US";
        rec.interimResults = true;
        $("dlg-mic-status").textContent = "Listening...";
        rec.onresult = (ev) => {
          let transcript = "";
          for (let i = 0; i < ev.results.length; i++) {
            transcript += ev.results[i][0].transcript;
          }
          $("input-mic-text").value = transcript;
        };
        rec.onend = () => {
          $("dlg-mic-status").textContent = "Tap Send to TV or type below";
        };
        rec.onerror = () => {
          $("dlg-mic-status").textContent = "Type below to dictate to TV";
        };
        rec.start();
      } catch (_) {
        $("dlg-mic-status").textContent = "Type below to dictate to TV";
      }
    } else {
      $("dlg-mic-status").textContent = "Type below to dictate to TV";
      setTimeout(() => $("input-mic-text").focus(), 100);
    }
  }

  // ── STARTUP BOOTSTRAP ───────────────────────────────────────────────────────────────
  async function init() {
    populateIcons();
    applyTheme(state.isDarkTheme);
    wireAllEvents();
    syncGlobalUI();

    try {
      const boot = await apiGet("/api/bootstrap");
      state.versionName = boot.versionName || state.versionName;
      state.versionCode = boot.versionCode || state.versionCode;
      state.isFdroid = !!boot.isFdroid;
      state.tvModel = boot.tvModel || "";
      if (boot.tvIp) {
        state.savedTvIp = boot.tvIp;
        localStorage.setItem("rna_web_tv_ip", boot.tvIp);
      }
      if (Array.isArray(boot.fonts) && boot.fonts.length > 0) state.fonts = boot.fonts;
      if (Array.isArray(boot.geminiModels) && boot.geminiModels.length > 0) state.geminiModels = boot.geminiModels;
      if (boot.selectedGeminiModel) state.selectedGeminiModel = boot.selectedGeminiModel;
      state.hasGeminiKey = !!boot.hasGeminiKey;
      if (Array.isArray(boot.agentStarterPrompts) && boot.agentStarterPrompts.length > 0) {
        state.agentStarterPrompts = boot.agentStarterPrompts;
      }
      if (Array.isArray(boot.apps)) state.tvApps = boot.apps;
      if (typeof boot.volumePercent === "number") updateVolumeUI(boot.volumePercent);
      if (typeof boot.perfMode === "boolean") {
        state.perfMode = boot.perfMode;
        localStorage.setItem("rna_web_perf", boot.perfMode ? "1" : "0");
      }
      if (!localStorage.getItem("rna_web_font_id") && boot.fontId) {
        applyFont(boot.fontId, false);
      } else {
        applyFont(state.fontId, false);
      }
    } catch (_) {}

    syncGlobalUI();
    loadInstallInfo(false);
    connectWebSocket();
    startPollLoop();

    // Auto-pair if opened via QR code `/?pin=XXXXXX`, otherwise try silent token reconnect
    const params = new URLSearchParams(window.location.search);
    const urlPin = (params.get("pin") || "").replace(/[^A-Za-z0-9]/g, "").toUpperCase().slice(0, 6);
    const modeStr = state.ppssppDefault ? "PPSSPP" : "XBOX";

    if (urlPin.length === 6) {
      updatePinSlots(urlPin);
      openRemoteModal("REMOTE");
      await pairWithPin(urlPin);
      try {
        window.history.replaceState({}, document.title, window.location.pathname);
      } catch (_) {}
    } else if (state.authToken) {
      try {
        const rec = await apiPost("/api/reconnect", {
          deviceId: state.deviceId,
          deviceName: state.controllerName,
          mode: modeStr
        });
        if (rec.status === "SUCCESS" || rec.status === "OK") {
          applyConnectedSession(rec);
        }
      } catch (_) {}
    }
  }

  document.addEventListener("DOMContentLoaded", init);
})();
