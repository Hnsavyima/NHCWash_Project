import { createRoot } from "react-dom/client";
import i18n from "./i18n";
import { refreshSiteDefaultLanguage } from "./i18n/siteDefaultLanguage";
import { installTranslationOverrides } from "./i18n/translationOverrides";
import "./index.css";
import App from "./App.tsx";

createRoot(document.getElementById("root")!).render(<App />);

// Après le rendu, jamais avant : le premier affichage ne doit pas attendre le réseau. La valeur reçue
// est mise en cache, si bien que les visites suivantes s'affichent d'emblée dans la bonne langue.
void refreshSiteDefaultLanguage(i18n);

// Textes modifiés depuis l'administration, appliqués par-dessus les traductions embarquées. Également
// après le rendu : la page est déjà lisible, et le reste si le serveur ne répond pas.
installTranslationOverrides(i18n);
