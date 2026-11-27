"use strict";

let accessToken = null;
let currentRole = null;
let lastRequest = null;
let latestCorrelationId = null;

const loginPanel = document.querySelector("#login-panel");
const sessionPanel = document.querySelector("#session-panel");
const loginForm = document.querySelector("#login-form");
const loginMessage = document.querySelector("#login-message");
const actionMessage = document.querySelector("#action-message");
const createButton = document.querySelector("#create-button");
const approveButton = document.querySelector("#approve-button");
const requestCard = document.querySelector("#request-card");

function correlationId() {
  return crypto.randomUUID();
}

function headers(withToken = true) {
  latestCorrelationId = correlationId();
  const result = {
    "Content-Type": "application/json",
    "X-Correlation-Id": latestCorrelationId
  };
  if (withToken && accessToken) {
    result.Authorization = `Bearer ${accessToken}`;
  }
  return result;
}

async function request(path, options = {}) {
  const { withToken = true, ...requestOptions } = options;
  return fetch(path, {
    ...requestOptions,
    headers: headers(withToken)
  });
}

async function readJson(response) {
  try {
    return await response.json();
  } catch {
    return {};
  }
}

function showMessage(element, body, response, success = false) {
  element.classList.toggle("success", success);
  const code = body.code || body.error || `HTTP_${response.status}`;
  const message = body.message || response.statusText || "Request could not be completed.";
  const correlation = body.correlationId
    || response.headers.get("X-Correlation-Id")
    || latestCorrelationId
    || "not provided";
  element.replaceChildren();

  const title = document.createElement("strong");
  title.textContent = `${response.status} · ${code}`;
  const detail = document.createElement("span");
  detail.textContent = message;
  const id = document.createElement("div");
  id.append("Correlation ID: ");
  const codeElement = document.createElement("code");
  codeElement.textContent = correlation;
  id.append(codeElement);
  element.append(title, detail, id);
  element.hidden = false;
}

function clearMessage(element) {
  element.hidden = true;
  element.replaceChildren();
}

async function signIn(event) {
  event.preventDefault();
  clearMessage(loginMessage);
  const formData = new FormData(loginForm);
  const button = loginForm.querySelector("button");
  button.disabled = true;

  try {
    const response = await request("/api/v1/auth/login", {
      method: "POST",
      withToken: false,
      body: JSON.stringify({
        username: formData.get("username"),
        password: formData.get("password")
      })
    });
    const body = await readJson(response);
    if (!response.ok) {
      showMessage(loginMessage, body, response);
      return;
    }

    accessToken = body.accessToken;
    const currentUserResponse = await request("/api/me");
    const currentUser = await readJson(currentUserResponse);
    if (!currentUserResponse.ok) {
      accessToken = null;
      showMessage(loginMessage, currentUser, currentUserResponse);
      return;
    }

    currentRole = currentUser.authorities
      .find((authority) => authority.startsWith("ROLE_"))
      ?.substring("ROLE_".length) || "USER";
    document.querySelector("#welcome-user").textContent = currentUser.username;
    const roleBadge = document.querySelector("#role-badge");
    roleBadge.textContent = currentRole;
    roleBadge.classList.toggle("manager", currentRole === "MANAGER");
    document.querySelector("#session-time").textContent =
      `${Math.ceil(body.expiresIn / 60)} minutes`;
    loginPanel.hidden = true;
    sessionPanel.hidden = false;
    loginForm.reset();
    clearMessage(actionMessage);
  } catch {
    showMessage(loginMessage, { code: "NETWORK_ERROR", message: "Could not reach the Purchases API." },
      { status: 0, statusText: "Network error", headers: new Headers() });
  } finally {
    button.disabled = false;
  }
}

async function createRequest() {
  clearMessage(actionMessage);
  createButton.disabled = true;
  const nowKey = `PR-${Date.now()}-${Math.floor(Math.random() * 1000)}`;
  const title = document.querySelector("#request-title").value.trim();

  try {
    const response = await request("/api/v1/purchase-requests", {
      method: "POST",
      body: JSON.stringify({ businessKey: nowKey, title })
    });
    const body = await readJson(response);
    if (!response.ok) {
      showMessage(actionMessage, body, response);
      return;
    }

    lastRequest = { id: body.id, status: body.status, businessKey: body.businessKey };
    document.querySelector("#request-http").textContent = `HTTP ${response.status}`;
    document.querySelector("#request-key").textContent = body.businessKey;
    document.querySelector("#request-status").textContent = body.status;
    requestCard.hidden = false;
    showMessage(actionMessage, {
      code: `HTTP_${response.status}`,
      message: `Purchase request created with status ${body.status}.`
    }, response, true);
  } catch {
    showMessage(actionMessage,
      { code: "NETWORK_ERROR", message: "Could not reach the Purchases API." },
      { status: 0, statusText: "Network error", headers: new Headers() });
  } finally {
    createButton.disabled = false;
  }
}

async function approveRequest() {
  if (!lastRequest) return;
  clearMessage(actionMessage);
  approveButton.disabled = true;
  const previousStatus = lastRequest.status;

  try {
    const response = await request(
      `/api/v1/purchase-requests/${encodeURIComponent(lastRequest.id)}/approve`,
      { method: "POST" }
    );
    const body = await readJson(response);
    if (!response.ok) {
      showMessage(actionMessage, body, response);
      document.querySelector("#request-status").textContent = previousStatus;
      if (response.status === 403) {
        actionMessage.append(document.createTextNode(
          ` Request status remains ${previousStatus}.`));
      }
      return;
    }

    lastRequest.status = body.status;
    document.querySelector("#request-status").textContent = body.status;
    showMessage(actionMessage, {
      code: `HTTP_${response.status}`,
      message: `Request status changed to ${body.status}.`
    }, response, true);
  } catch {
    showMessage(actionMessage,
      { code: "NETWORK_ERROR", message: "Could not reach the Purchases API." },
      { status: 0, statusText: "Network error", headers: new Headers() });
  } finally {
    approveButton.disabled = false;
  }
}

async function signOut() {
  accessToken = null;
  currentRole = null;
  lastRequest = null;
  requestCard.hidden = true;
  sessionPanel.hidden = true;
  loginPanel.hidden = false;
  clearMessage(actionMessage);
  loginForm.reset();
  document.querySelector("#username").focus();

  try {
    const response = await request("/api/me", { withToken: false });
    const body = await readJson(response);
    if (response.status === 401) {
      showMessage(loginMessage, body, response);
    } else {
      showMessage(loginMessage, {
        code: body.code || `HTTP_${response.status}`,
        message: "Signed out. The token-free API check did not return 401."
      }, response);
    }
  } catch {
    showMessage(loginMessage,
      { code: "NETWORK_ERROR", message: "Signed out, but the API could not be reached." },
      { status: 0, statusText: "Network error", headers: new Headers() });
  }
}

loginForm.addEventListener("submit", signIn);
createButton.addEventListener("click", createRequest);
approveButton.addEventListener("click", approveRequest);
document.querySelector("#logout-button").addEventListener("click", signOut);
