Scalar.createApiReference('#app', {
  url: 'openapi.yaml',
  // Scalar otherwise resolves the spec's relative server URL from the origin root.
  servers: [{ url: new URL('../../api/v1', window.location.href).pathname, description: '현재 서버' }],
  withDefaultFonts: false,
});
