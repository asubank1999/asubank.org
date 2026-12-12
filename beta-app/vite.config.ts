import path from "path";
import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import tailwindcss from "@tailwindcss/vite";

// Built by .github/workflows/beta.yml into ../beta, served at https://asubank.org/beta/
export default defineConfig({
  base: "/beta/",
  plugins: [react(), tailwindcss()],
  resolve: { alias: { "@": path.resolve(__dirname, "./src") } },
  build: { outDir: "../beta", emptyOutDir: true },
});
