import React, { useState } from 'react';
import { Calculator, Sparkles } from 'lucide-react';
import { api, formatINR } from '../../shared/api/client';

export default function MealPlannerPanel({ currentZone, onApplyPlan }) {
  const [people, setPeople] = useState(2);
  const [budgetRupees, setBudgetRupees] = useState(300);
  const [vegOnly, setVegOnly] = useState(true);
  const [query, setQuery] = useState('');
  const [result, setResult] = useState(null);
  const [loading, setLoading] = useState(false);

  const handlePlan = async (e) => {
    e.preventDefault();
    setLoading(true);
    try {
      const data = await api.planMeals({
        people: Number(people),
        budgetPaise: Math.round(Number(budgetRupees) * 100),
        vegOnly,
        zone: currentZone === 'All Cities' ? '' : currentZone,
        query,
      });
      setResult(data);
    } catch (err) {
      setResult({ options: [], message: err.message || 'Could not compute meal plan.' });
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="cr-planner-box">
      <div className="cr-planner-head">
        <Calculator size={18} />
        <div>
          <strong>Delivered-Budget Meal Planner</strong>
          <span>Includes ₹40 delivery + ₹20 demo charges per single kitchen</span>
        </div>
      </div>

      <form className="cr-planner-form" onSubmit={handlePlan}>
        <label>
          People
          <input type="number" min="1" max="10" value={people} onChange={(e) => setPeople(e.target.value)} />
        </label>
        <label>
          Max Total (₹)
          <input type="number" min="100" max="5000" step="10" value={budgetRupees} onChange={(e) => setBudgetRupees(e.target.value)} />
        </label>
        <label>
          Dish Hint
          <input type="text" placeholder="dosa, biryani..." value={query} onChange={(e) => setQuery(e.target.value)} />
        </label>
        <label className="cr-planner-check">
          <input type="checkbox" checked={vegOnly} onChange={(e) => setVegOnly(e.target.checked)} />
          Veg Only
        </label>
        <button type="submit" className="cr-btn-primary" disabled={loading}>
          <Sparkles size={14} /> {loading ? 'Calculating...' : 'Plan Meal'}
        </button>
      </form>

      {result && (
        <div className="cr-planner-results">
          <p className="cr-planner-msg">{result.message}</p>
          <div className="cr-planner-grid">
            {(result.options || []).map((opt, idx) => (
              <div key={idx} className="cr-planner-card">
                <div className="cr-meal-card-top">
                  <strong>{opt.kitchenName}</strong>
                  <span>{formatINR(opt.totalPaise)} total</span>
                </div>
                {opt.items.map((it, i) => (
                  <div key={i} className="cr-meal-card-sub">
                    {it.quantity} × {it.name} ({it.servingInfo})
                  </div>
                ))}
                <button type="button" className="cr-btn-outline" onClick={() => onApplyPlan(opt)}>
                  Use This Meal
                </button>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
}
