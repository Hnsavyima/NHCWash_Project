package com.nhcwash.backend.configs;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;

/**
 * Forme d'erreur unique pour toute l'API — {@code application/problem+json} (RFC 7807).
 *
 * <p>Avant cette classe, une même API renvoyait <b>trois</b> corps d'erreur différents selon l'origine de
 * l'échec : le corps par défaut de {@link ResponseStatusException}, le corps {@code errors[]} de la
 * validation Bean, et la page {@code /error} de Spring Boot pour toute exception inattendue. Le client
 * devait deviner lequel lire. Ici, les trois convergent vers un seul {@link ProblemDetail}
 * ({@code type}, {@code title}, {@code status}, {@code detail}, {@code instance}).
 *
 * <p>Compatibilité front garantie : {@code frontend/src/lib/api.ts} lit déjà, dans cet ordre,
 * {@code detail} puis {@code title} — les deux champs RFC 7807. Aucune modification du client n'est
 * nécessaire. Le champ {@code detail} est donc toujours renseigné ici, jamais laissé nul.
 *
 * <p>Les clés effectivement présentes sont {@code title}, {@code status}, {@code detail} et
 * {@code instance}. Le champ {@code type} n'apparaît pas : sa valeur par défaut RFC 7807 est
 * {@code about:blank} (« pas de type de problème spécifique »), que Spring omet volontairement à la
 * sérialisation. C'est le cas sur <b>tous</b> les chemins, y compris ceux gérés par la classe mère —
 * l'enveloppe reste donc bien identique partout.
 *
 * <p>La classe étend {@link ResponseEntityExceptionHandler} : Spring convertit déjà en
 * {@link ProblemDetail} ses propres exceptions MVC (route inconnue, JSON illisible, méthode HTTP non
 * supportée…), ce qui étend l'unification aux erreurs que nous ne levons pas nous-mêmes.
 *
 * <p><b>Attention à l'ordre des handlers.</b> Le filet de sécurité {@code handleAnyOtherException} capture
 * {@link Exception}. Sans le handler {@link AuthorizationDeniedException} déclaré ci-dessous, les refus de
 * {@code @PreAuthorize} (12 occurrences dans les contrôleurs) seraient avalés par ce filet et renvoyés en
 * <b>500 au lieu de 403</b> : ils sont levés à l'intérieur du DispatcherServlet et n'atteignent donc plus
 * {@code ExceptionTranslationFilter} une fois interceptés ici.
 *
 * <p>Hors périmètre volontairement (ces réponses ne passent pas par le DispatcherServlet et gardent leur
 * forme propre, dont dépend le front) : le corps {@code ACCOUNT_SUSPENDED} retourné — et non levé — par
 * {@code AuthController}, et le 429 écrit directement par {@code RateLimitFilter}.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    /** Clé d'extension portant le détail des champs invalides, en plus du {@code detail} lisible. */
    private static final String ERRORS_PROPERTY = "errors";

    /**
     * Erreurs métier levées explicitement par les services (le cas très majoritaire : 118 occurrences).
     * Le statut et la raison d'origine sont conservés tels quels.
     */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ProblemDetail> handleResponseStatusException(
            ResponseStatusException ex, HttpServletRequest request) {
        HttpStatusCode status = ex.getStatusCode();
        // getReason() est nul quand l'exception est levée sans message : on retombe alors sur le libellé
        // standard du statut, pour que "detail" soit toujours exploitable côté client.
        String detail = ex.getReason() != null && !ex.getReason().isBlank()
                ? ex.getReason()
                : defaultReasonPhrase(status);
        return ResponseEntity.status(status).body(problem(status, detail, request));
    }

    /**
     * Refus d'autorisation au niveau méthode ({@code @PreAuthorize}). Doit être déclaré explicitement :
     * sans lui, le filet {@link Exception} transformerait un 403 légitime en 500.
     */
    @ExceptionHandler({ AuthorizationDeniedException.class, AccessDeniedException.class })
    public ResponseEntity<ProblemDetail> handleAccessDenied(RuntimeException ex, HttpServletRequest request) {
        log.debug("Accès refusé : {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(problem(HttpStatus.FORBIDDEN, "Accès refusé.", request));
    }

    /**
     * Filet de sécurité : toute exception non prévue devient un 500 générique. Le corps ne contient
     * jamais de stack trace ni de message technique — celui-ci part uniquement dans les logs serveur.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleAnyOtherException(Exception ex, HttpServletRequest request) {
        log.error("Erreur non gérée : {}", ex.getMessage(), ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(problem(HttpStatus.INTERNAL_SERVER_ERROR, "Une erreur interne est survenue.", request));
    }

    /**
     * Validation Bean ({@code @Valid}) : le {@code detail} par défaut de Spring est le générique
     * « Invalid request content. », inutilisable en interface. On le remplace par le premier message de
     * champ, et on expose la liste complète sous {@code errors[]} — dont la forme
     * {@code {field, defaultMessage}} reste celle que sait déjà lire {@code lib/api.ts}.
     */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {

        List<Map<String, String>> fieldErrors = new ArrayList<>();
        for (ObjectError error : ex.getBindingResult().getAllErrors()) {
            String field = error instanceof FieldError fe ? fe.getField() : error.getObjectName();
            String message = error.getDefaultMessage() != null ? error.getDefaultMessage() : "Valeur invalide";
            Map<String, String> entry = new LinkedHashMap<>();
            entry.put("field", field);
            entry.put("defaultMessage", message);
            fieldErrors.add(entry);
        }

        String detail = fieldErrors.isEmpty()
                ? "Requête invalide."
                : fieldErrors.get(0).get("field") + " : " + fieldErrors.get(0).get("defaultMessage");

        ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
        body.setProperty(ERRORS_PROPERTY, fieldErrors);
        if (request instanceof ServletWebRequest servletRequest) {
            body.setInstance(URI.create(servletRequest.getRequest().getRequestURI()));
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    /** Enveloppe commune : même statut, même {@code detail} non nul, même {@code instance} partout. */
    private static ProblemDetail problem(HttpStatusCode status, String detail, HttpServletRequest request) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(status, detail);
        if (request != null && request.getRequestURI() != null) {
            body.setInstance(URI.create(request.getRequestURI()));
        }
        return body;
    }

    /** Libellé standard du statut ("Not Found", "Bad Request"…), ou le code brut s'il est non standard. */
    private static String defaultReasonPhrase(HttpStatusCode status) {
        HttpStatus resolved = HttpStatus.resolve(status.value());
        return resolved != null ? resolved.getReasonPhrase() : String.valueOf(status.value());
    }
}
