import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';
import LanguageDetector from 'i18next-browser-languagedetector';

import fr from './locales/fr.json';
import en from './locales/en.json';
import nl from './locales/nl.json';
import de from './locales/de.json';
import {
  cachedSiteDefaultLanguage,
  initLanguageState,
  visitorChosenLanguage,
} from './siteDefaultLanguage';

initLanguageState();

const detector = new LanguageDetector();

/**
 * Position « localStorage » de la chaîne de détection, mais restreinte à un vrai choix.
 *
 * `i18nextLng` est écrit par deux voies : le choix du visiteur, et le cache automatique du détecteur
 * (`caches: ['localStorage']`). Sans cette distinction, la langue déduite du navigateur lors de la
 * toute première visite se figerait dans `i18nextLng` et l'emporterait ensuite définitivement sur la
 * langue par défaut du site — le réglage de l'administrateur n'aurait d'effet qu'une seule fois.
 */
detector.addDetector({
  name: 'visitorChoice',
  lookup: () => visitorChosenLanguage(),
});

/**
 * Langue par défaut choisie par l'administrateur, telle que connue lors de la visite précédente.
 * Lecture synchrone : elle n'ajoute aucune attente au premier rendu. Absente à la toute première
 * visite, la détection passe alors à `navigator` puis à `fallbackLng`.
 */
detector.addDetector({
  name: 'siteDefault',
  lookup: () => cachedSiteDefaultLanguage(),
});

i18n
  .use(detector)
  .use(initReactI18next)
  .init({
    resources: {
      fr: { translation: fr },
      en: { translation: en },
      nl: { translation: nl },
      de: { translation: de },
    },
    supportedLngs: ['fr', 'en', 'nl', 'de'],
    fallbackLng: 'fr',
    interpolation: {
      escapeValue: false,
    },
    react: {
      /**
       * Sans cela, les textes modifiés depuis l'administration n'apparaîtraient qu'au rechargement
       * suivant : react-i18next n'écoute pas les ajouts de ressources par défaut, et la fusion des
       * surcharges (voir `translationOverrides.ts`) ne déclencherait aucun rendu.
       */
      bindI18nStore: 'added',
    },
    detection: {
      /**
       * Choix explicite du visiteur → langue par défaut du site → langue du navigateur → `fallbackLng`.
       * La langue par défaut de l'administrateur passe donc devant le navigateur : c'est l'éditeur du
       * site qui décide dans quelle langue un nouveau visiteur est accueilli, le sélecteur restant à un
       * clic pour en changer.
       */
      order: ['visitorChoice', 'siteDefault', 'navigator'],
      caches: ['localStorage'],
      /** Default i18next key; kept in sync by `applyPreferredLanguage` when loading the user from the API */
      lookupLocalStorage: 'i18nextLng',
    },
  });

export default i18n;
