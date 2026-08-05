package com.nhcwash.backend.services;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.nhcwash.backend.util.Messages;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;

/**
 * Machine translation of review comments through the DeepL API.
 *
 * <p>This is the project's <b>first</b> server-side outbound HTTP call: Stripe goes through its own SDK and
 * the goQR.me image is fetched by the visitor's browser, not by us. It therefore follows
 * {@link StripeService}'s conventions deliberately rather than inventing new ones — key read from a property
 * with an empty default, a startup warning when unset, {@code 503} when a call is attempted unconfigured,
 * explicit timeouts, and a failure taxonomy that never blames the visitor for an outage.
 *
 * <p>Timeouts are shorter than Stripe's (5 s / 10 s against 10 s / 30 s) on purpose: a payment is worth
 * waiting for, a "Translate" button is not. A slow provider must not pin a request thread behind a
 * convenience feature.
 */
@Service
@Slf4j
public class DeepLTranslationService {

    /** Connection establishment budget. */
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);

    /** Response read budget. */
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);

    /** DeepL signals a depleted character quota with this non-standard status. */
    private static final int DEEPL_QUOTA_EXCEEDED = 456;

    @Value("${deepl.api.key:}")
    private String apiKey;

    /**
     * Free plans are served by {@code api-free.deepl.com}; paid plans by {@code api.deepl.com}. Overridable
     * so switching plan is a configuration change, not a code change.
     */
    @Value("${deepl.api.url:https://api-free.deepl.com/v2/translate}")
    private String apiUrl;

    private RestClient restClient;

    @PostConstruct
    void init() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(CONNECT_TIMEOUT);
        factory.setReadTimeout(READ_TIMEOUT);
        this.restClient = RestClient.builder().requestFactory(factory).build();
        if (!isConfigured()) {
            log.warn("deepl.api.key is empty — review translation will answer 503 until configured");
        }
    }

    /** True when a DeepL key is configured, so the translate endpoint can do any work at all. */
    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    /** One translated comment plus the source language DeepL detected for it. */
    public record Result(String translatedText, String detectedSourceLang) {
    }

    /**
     * DeepL's wire format, as plain records.
     *
     * <p>Deliberately <b>not</b> a databind tree type. Spring Boot 4 performs HTTP message conversion with
     * Jackson 3 ({@code tools.jackson}), while this project also carries Jackson 2 on the classpath on
     * purpose (see the {@code spring-boot-jackson2} dependency) for services that drive an
     * {@code ObjectMapper} directly. Handing a Jackson 2 {@code JsonNode} to the HTTP converter mixes the
     * two generations and fails at response parsing — records sidestep the question entirely and state the
     * two-field contract explicitly.
     *
     * <p>{@code @JsonProperty} is safe here: annotations were not renamed between the generations (a single
     * {@code com.fasterxml.jackson.annotation} artifact serves both), which is why the HTTP-bound
     * {@code StripePaymentConfirmDto} already uses it.
     */
    record DeepLResponse(List<DeepLTranslated> translations) {
    }

    record DeepLTranslated(
            String text,
            @JsonProperty("detected_source_language") String detectedSourceLanguage) {
    }

    /**
     * Maps a site interface language (fr/en/nl/de) to a DeepL target code.
     *
     * <p>DeepL rejects a bare {@code EN} as a <i>target</i> (it wants a variant); {@code EN-GB} is the
     * European choice, consistent with a Belgian shop. The other three site languages map straight through.
     *
     * @return the DeepL target code, or {@code null} when the language is not one the site serves
     */
    public static String toDeepLTarget(String uiLanguage) {
        if (uiLanguage == null || uiLanguage.isBlank()) {
            return null;
        }
        // "en-GB", "en_US" and "en" must all resolve to the same site language.
        String base = uiLanguage.trim().toLowerCase(Locale.ROOT).replace('_', '-');
        int dash = base.indexOf('-');
        if (dash > 0) {
            base = base.substring(0, dash);
        }
        return switch (base) {
            case "fr" -> "FR";
            case "en" -> "EN-GB";
            case "nl" -> "NL";
            case "de" -> "DE";
            default -> null;
        };
    }

    /**
     * Translates one text into {@code deepLTargetLang} (already mapped by {@link #toDeepLTarget}).
     *
     * @throws ResponseStatusException 503 when unconfigured, out of quota, rate-limited or unreachable;
     *                                 502 when DeepL answers something unusable
     */
    public Result translate(String text, String deepLTargetLang) {
        if (!isConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    Messages.get("error.translation.notConfigured"));
        }
        if (text == null || text.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, Messages.get("error.translation.emptyText"));
        }

        Map<String, Object> payload = Map.of(
                "text", List.of(text),
                "target_lang", deepLTargetLang);

        try {
            DeepLResponse body = restClient.post()
                    .uri(apiUrl)
                    .header("Authorization", "DeepL-Auth-Key " + apiKey.trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(DeepLResponse.class);

            DeepLTranslated first = (body == null || body.translations() == null || body.translations().isEmpty())
                    ? null
                    : body.translations().get(0);
            String translated = first == null ? null : first.text();
            if (translated == null || translated.isBlank()) {
                log.error("DeepL returned no usable translation for target {}", deepLTargetLang);
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                        Messages.get("error.translation.emptyResponse"));
            }
            return new Result(translated, first.detectedSourceLanguage());

        } catch (ResourceAccessException e) {
            // Timeout or connection failure. Same reasoning as StripeService: unreachable is not the
            // visitor's fault, so 503 (retryable) rather than 4xx.
            log.error("DeepL connectivity error: {}", e.getMessage(), e);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    Messages.get("error.translation.unreachable"));
        } catch (HttpClientErrorException e) {
            int status = e.getStatusCode().value();
            if (status == DEEPL_QUOTA_EXCEEDED) {
                // Monthly character allowance spent. Not retryable this month, but still not a client error.
                log.error("DeepL quota exhausted (456)");
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        Messages.get("error.translation.quotaExceeded"));
            }
            if (status == HttpStatus.TOO_MANY_REQUESTS.value()) {
                log.warn("DeepL rate-limited this instance (429)");
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        Messages.get("error.translation.rateLimited"));
            }
            if (status == HttpStatus.FORBIDDEN.value() || status == HttpStatus.UNAUTHORIZED.value()) {
                // Bad or revoked key: our misconfiguration, never something the visitor can fix.
                log.error("DeepL rejected our credentials ({})", status);
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        Messages.get("error.translation.invalidCredentials"));
            }
            log.error("DeepL client error {}: {}", status, e.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, Messages.get("error.translation.providerError"));
        } catch (HttpServerErrorException e) {
            log.error("DeepL server error {}: {}", e.getStatusCode().value(), e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    Messages.get("error.translation.providerUnavailable"));
        } catch (RestClientException e) {
            // Catch-all for the rest of the client stack — most importantly a response body we cannot
            // deserialise. Anything reaching here is a fault in the exchange with a third party, so it must
            // surface as 502, never as an unhandled 500: an external API's misbehaviour is not an internal
            // server error, and the visitor is owed a readable sentence either way. The three catches above
            // are subclasses of this one and keep their more precise mapping.
            log.error("DeepL exchange failed: {}", e.getMessage(), e);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, Messages.get("error.translation.providerError"));
        }
    }
}
