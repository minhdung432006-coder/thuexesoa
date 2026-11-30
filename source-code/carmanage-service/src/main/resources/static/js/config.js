/* Một đầu mối API cho toàn bộ giao diện; không đặt mật khẩu hoặc khóa tại đây. */
const gatewayOrigin = location.port === "8088"
  ? location.origin
  : `${location.protocol}//${location.hostname}:8088`;
window.VELODRIVE_CONFIG = Object.freeze({
  apiOrigin: gatewayOrigin,
  authOrigin: gatewayOrigin,
  rentalOrigin: gatewayOrigin,
  timeoutMs: 12000,
});
