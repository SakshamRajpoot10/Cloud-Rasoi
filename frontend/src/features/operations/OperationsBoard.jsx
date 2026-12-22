import React, { useState, useEffect, useCallback } from 'react';
import { RefreshCw, ChefHat, Truck, CheckCircle2, XCircle, AlertTriangle, Package } from 'lucide-react';
import { api, formatINR } from '../../shared/api/client';

export default function OperationsBoard({ mode = 'kitchen', currentUser, onRequireAuth, onBackHome }) {
  const [orders, setOrders] = useState([]);
  const [menuItems, setMenuItems] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [actionBusy, setActionBusy] = useState(null);

  const isStaff = currentUser && ['KITCHEN_MANAGER', 'DISPATCHER', 'RIDER', 'ADMIN'].includes(currentUser.role);

  const loadData = useCallback(async () => {
    if (!isStaff) return;
    setLoading(true);
    setError('');
    try {
      const list = await api.getOperationsOrders();
      setOrders(list || []);
      const kitchenId = currentUser.assignedKitchenId || 'k_dosa_express';
      if (mode === 'kitchen') {
        const items = await api.getKitchenMenu(kitchenId).catch(() => []);
        setMenuItems(items || []);
      }
    } catch (err) {
      setError(err.message || 'Could not load operations queue.');
    } finally {
      setLoading(false);
    }
  }, [isStaff, currentUser, mode]);

  useEffect(() => {
    loadData();
    const timer = setInterval(loadData, 8000);
    return () => clearInterval(timer);
  }, [loadData]);

  const handleTransition = async (orderId, nextStatus, cashCollected = false) => {
    setActionBusy(orderId + '_' + nextStatus);
    setError('');
    try {
      await api.transitionOrder(orderId, nextStatus, `Updated via ${mode} board`, cashCollected);
      await loadData();
    } catch (err) {
      setError(err.message || 'Transition failed.');
    } finally {
      setActionBusy(null);
    }
  };

  const handleToggleItem = async (item) => {
    const kitchenId = currentUser.assignedKitchenId || 'k_dosa_express';
    try {
      await api.updateMenuItem(kitchenId, item.publicId || item.id, { available: !item.available });
      await loadData();
    } catch (err) {
      setError(err.message || 'Could not update item availability.');
    }
  };

  if (!isStaff) {
    return (
      <section className="cr-ops-shell">
        <div className="cr-ops-gate">
          <AlertTriangle size={36} />
          <h2>Staff Sign-In Required</h2>
          <p>
            The {mode === 'kitchen' ? 'Kitchen Board' : 'Dispatch & Courier Board'} requires an authorized staff role
            (<code>KITCHEN_MANAGER</code>, <code>DISPATCHER</code>, <code>RIDER</code>, or <code>ADMIN</code>).
          </p>
          <p className="cr-ops-hint">Local demo accounts are generated in <code>.local/demo-accounts.json</code>.</p>
          <div className="cr-ops-gate-actions">
            <button type="button" className="cr-btn-primary" onClick={() => onRequireAuth('Sign in with a staff demo account')}>
              Sign In as Staff
            </button>
            <button type="button" className="cr-btn-outline" onClick={onBackHome}>Back to Storefront</button>
          </div>
        </div>
      </section>
    );
  }

  const placedCount = orders.filter((o) => o.status === 'PLACED').length;
  const prepCount = orders.filter((o) => ['ACCEPTED', 'PREPARING'].includes(o.status)).length;
  const readyCount = orders.filter((o) => o.status === 'READY').length;
  const deliveredCount = orders.filter((o) => o.status === 'DELIVERED').length;

  return (
    <section className="cr-ops-shell">
      <div className="cr-ops-header">
        <div>
          <div className="cr-ops-kicker">
            {mode === 'kitchen' ? <ChefHat size={18} /> : <Truck size={18} />}
            <span>LOCAL OPERATIONS • {currentUser.role}</span>
          </div>
          <h1>{mode === 'kitchen' ? 'Kitchen Order Board' : 'Dispatch & Delivery Board'}</h1>
        </div>
        <div className="cr-ops-controls">
          <button type="button" className="cr-btn-outline" onClick={loadData} disabled={loading}>
            <RefreshCw size={15} /> Refresh
          </button>
          <button type="button" className="cr-btn-outline" onClick={onBackHome}>Storefront</button>
        </div>
      </div>

      <div className="cr-ops-stats">
        <div className="cr-stat-card"><span>New Placed</span><strong>{placedCount}</strong></div>
        <div className="cr-stat-card"><span>In Prep</span><strong>{prepCount}</strong></div>
        <div className="cr-stat-card"><span>Ready</span><strong>{readyCount}</strong></div>
        <div className="cr-stat-card"><span>Delivered</span><strong>{deliveredCount}</strong></div>
      </div>

      {error && <div className="cr-inline-error">{error}</div>}

      <div className="cr-ops-grid">
        {orders.length === 0 ? (
          <div className="cr-ops-empty">
            <Package size={32} />
            <p>No orders in your queue yet. Place a test order from the storefront to see live fulfillment here.</p>
          </div>
        ) : (
          orders.map((order) => (
            <div key={order.publicId || order.id} className="cr-ops-card">
              <div className="cr-ops-card-head">
                <div>
                  <strong>{order.publicId || `#${order.id}`}</strong>
                  <span className="cr-ops-kitchen">{order.kitchenPublicId}</span>
                </div>
                <span className={`cr-status-pill cr-status-${(order.status || '').toLowerCase()}`}>
                  {order.status}
                </span>
              </div>

              <div className="cr-ops-items">
                {(order.items || []).map((it, idx) => (
                  <div key={idx} className="cr-ops-item-line">
                    <span>{it.quantity} × {it.name}</span>
                    <span>{it.isVeg ? 'VEG' : 'NON-VEG'}</span>
                  </div>
                ))}
              </div>

              <div className="cr-ops-meta">
                <span>Total: <strong>{formatINR(order.totalPaise ?? order.totalAmount * 100)}</strong></span>
                <span>Payment: <strong>{order.paymentMethod} ({order.paymentStatus})</strong></span>
              </div>

              <div className="cr-ops-actions">
                {order.status === 'PLACED' && (
                  <>
                    <button type="button" className="cr-btn-primary" disabled={!!actionBusy} onClick={() => handleTransition(order.publicId, 'ACCEPTED')}>
                      <CheckCircle2 size={14} /> Accept
                    </button>
                    <button type="button" className="cr-btn-danger" disabled={!!actionBusy} onClick={() => handleTransition(order.publicId, 'REJECTED')}>
                      <XCircle size={14} /> Reject
                    </button>
                  </>
                )}
                {order.status === 'ACCEPTED' && (
                  <button type="button" className="cr-btn-primary" disabled={!!actionBusy} onClick={() => handleTransition(order.publicId, 'PREPARING')}>
                    Start Preparing
                  </button>
                )}
                {order.status === 'PREPARING' && (
                  <button type="button" className="cr-btn-primary" disabled={!!actionBusy} onClick={() => handleTransition(order.publicId, 'READY')}>
                    Mark Ready
                  </button>
                )}
                {order.status === 'READY' && (
                  <button type="button" className="cr-btn-primary" disabled={!!actionBusy} onClick={() => handleTransition(order.publicId, 'PICKED_UP')}>
                    Picked Up
                  </button>
                )}
                {order.status === 'PICKED_UP' && (
                  <button type="button" className="cr-btn-primary" disabled={!!actionBusy} onClick={() => handleTransition(order.publicId, 'OUT_FOR_DELIVERY')}>
                    Out for Delivery
                  </button>
                )}
                {order.status === 'OUT_FOR_DELIVERY' && (
                  <button
                    type="button"
                    className="cr-btn-primary"
                    disabled={!!actionBusy}
                    onClick={() => handleTransition(order.publicId, 'DELIVERED', order.paymentMethod === 'COD')}
                  >
                    {order.paymentMethod === 'COD' ? 'Delivered & Cash Collected' : 'Mark Delivered'}
                  </button>
                )}
              </div>
            </div>
          ))
        )}
      </div>

      {mode === 'kitchen' && menuItems.length > 0 && (
        <div className="cr-ops-inventory">
          <h3>Live Menu Availability ({currentUser.assignedKitchenId || 'k_dosa_express'})</h3>
          <div className="cr-inventory-grid">
            {menuItems.map((item) => (
              <div key={item.publicId || item.id} className="cr-inventory-row">
                <div>
                  <strong>{item.name}</strong>
                  <span>{formatINR(item.pricePaise)} • Stock: {item.stockQty}</span>
                </div>
                <button
                  type="button"
                  className={item.available ? 'cr-toggle-on' : 'cr-toggle-off'}
                  onClick={() => handleToggleItem(item)}
                >
                  {item.available ? 'Available' : 'Sold Out'}
                </button>
              </div>
            ))}
          </div>
        </div>
      )}
    </section>
  );
}
