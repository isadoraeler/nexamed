// Endereço da API: local no computador, produção no GitHub Pages.
const hostname = typeof window !== "undefined" && window.location
  ? window.location.hostname
  : "";
const ehLocal = !hostname || hostname === "localhost" || hostname === "127.0.0.1";

const CONFIG = {
  API_URL: ehLocal ? "http://localhost:8080" : "https://nexamed-api.onrender.com",
  DORME: !ehLocal,
};
