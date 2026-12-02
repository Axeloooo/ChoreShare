import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

export default defineConfig({
  plugins: [react()],
  // Keep the REACT_APP_* variable names (REACT_APP_SERVER_URI).
  envPrefix: "REACT_APP_",
  // Same output directory as react-scripts build.
  build: { outDir: "build" },
  server: { port: 3000 },
});
