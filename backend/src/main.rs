use axum::{
    extract::{Request, State},
    http::{header::HeaderMap, StatusCode},
    middleware::{self, Next},
    response::Response,
    routing::{get, post},
    Json, Router,
};
use serde::{Deserialize, Serialize};
use std::sync::{Arc, Mutex};
use uuid::Uuid;

#[derive(Clone, Debug, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "snake_case")]
enum ObservationSource { AndroidNotification }

#[derive(Clone, Debug, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "snake_case")]
enum ObservationStatus { Unverified }

#[derive(Debug, Deserialize)]
struct NewObservation {
    source: ObservationSource,
    provider: String,
    amount_minor: i64,
    currency: String,
    external_reference: Option<String>,
}

#[derive(Clone, Debug, Serialize)]
struct Observation {
    id: Uuid,
    source: ObservationSource,
    provider: String,
    amount_minor: i64,
    currency: String,
    external_reference: Option<String>,
    status: ObservationStatus,
}

type Store = Arc<Mutex<Vec<Observation>>>;

async fn health() -> &'static str { "ok" }

async fn create_observation(
    State(store): State<Store>,
    Json(payload): Json<NewObservation>,
) -> Result<(StatusCode, Json<Observation>), (StatusCode, &'static str)> {
    if payload.amount_minor <= 0 || payload.provider.trim().is_empty() || payload.currency != "COP" {
        return Err((StatusCode::BAD_REQUEST, "invalid observation"));
    }
    let observation = Observation {
        id: Uuid::new_v4(),
        source: payload.source,
        provider: payload.provider,
        amount_minor: payload.amount_minor,
        currency: payload.currency,
        external_reference: payload.external_reference,
        status: ObservationStatus::Unverified,
    };
    store.lock().map_err(|_| (StatusCode::INTERNAL_SERVER_ERROR, "lock error"))?
        .push(observation.clone());
    Ok((StatusCode::CREATED, Json(observation)))
}

async fn list_observations(State(store): State<Store>) -> Result<Json<Vec<Observation>>, StatusCode> {
    Ok(Json(store.lock().map_err(|_| StatusCode::INTERNAL_SERVER_ERROR)?.clone()))
}

/// The bearer token from the Authorization header, or None.
fn extract_bearer(headers: &HeaderMap) -> Option<&str> {
    headers
        .get(axum::http::header::AUTHORIZATION)?
        .to_str()
        .ok()?
        .strip_prefix("Bearer ")
}

/// Whether a request may pass. No configured token means the API is open.
fn authorized(headers: &HeaderMap, token: Option<&str>) -> bool {
    match token {
        None => true,
        Some(expected) => extract_bearer(headers) == Some(expected),
    }
}

async fn require_token(
    State(token): State<Option<String>>,
    req: Request,
    next: Next,
) -> Result<Response, StatusCode> {
    // /health stays open for Docker and uptime probes; the rest is gated.
    if req.uri().path() != "/health" && !authorized(req.headers(), token.as_deref()) {
        return Err(StatusCode::UNAUTHORIZED);
    }
    Ok(next.run(req).await)
}

#[tokio::main]
async fn main() -> std::io::Result<()> {
    let store: Store = Arc::new(Mutex::new(Vec::new()));
    // Set only when the API is exposed beyond the loopback; /health stays open.
    let token: Option<String> = std::env::var("QR_LIBRE_TOKEN")
        .ok()
        .filter(|value| !value.is_empty());
    let app = Router::new()
        .route("/health", get(health))
        .route("/v1/observations", post(create_observation).get(list_observations))
        .with_state(store)
        .layer(middleware::from_fn_with_state(token, require_token));
    // Loopback by default; the container image overrides it to 0.0.0.0.
    let bind = std::env::var("QR_LIBRE_BIND").unwrap_or_else(|_| "127.0.0.1:3000".into());
    let listener = tokio::net::TcpListener::bind(&bind).await?;
    axum::serve(listener, app).await
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn notifications_are_unverified_by_design() {
        assert_eq!(serde_json::to_string(&ObservationStatus::Unverified).unwrap(), "\"unverified\"");
    }

    #[test]
    fn observation_source_is_distinct_from_verified_payment() {
        assert_eq!(serde_json::to_string(&ObservationSource::AndroidNotification).unwrap(), "\"android_notification\"");
    }

    #[test]
    fn bearer_token_is_stripped_from_the_header() {
        let mut headers = HeaderMap::new();
        headers.insert(
            axum::http::header::AUTHORIZATION,
            axum::http::HeaderValue::from_static("Bearer secreto"),
        );
        assert_eq!(extract_bearer(&headers), Some("secreto"));
    }

    #[test]
    fn no_token_is_open_and_a_wrong_token_is_rejected() {
        let mut headers = HeaderMap::new();
        assert!(authorized(&headers, None));

        headers.insert(
            axum::http::header::AUTHORIZATION,
            axum::http::HeaderValue::from_static("Bearer equivocado"),
        );
        assert!(!authorized(&headers, Some("correcto")));

        let mut headers = HeaderMap::new();
        headers.insert(
            axum::http::header::AUTHORIZATION,
            axum::http::HeaderValue::from_static("Bearer correcto"),
        );
        assert!(authorized(&headers, Some("correcto")));
    }
}
