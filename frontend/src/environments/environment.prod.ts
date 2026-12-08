export const environment = {
  // The SPA and its API share a base path, including when mounted under /portal/.
  apiUrl: new URL('.', document.baseURI).pathname.replace(/\/$/, '')
};
