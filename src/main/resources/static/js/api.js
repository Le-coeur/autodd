const API = {
    async loadBatches() {
        const response = await fetch("/api/customer/batches");
        return await response.json();
    },

    async generateBatch(requestData) {
        const response = await fetch("/api/customer/generateBatch", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify(requestData)
        });
        return await response.json();
    },

    startSimulation(requestData) {
        return fetch("/api/calculate/adjust", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify(requestData)
        });
    },

    async loadSimulationList() {
        const response = await fetch("/api/simulation/list");
        return await response.json();
    },

    async loadRounds(id) {
        const response = await fetch(`/api/simulation/${id}/rounds`);
        return await response.json();
    },

    async loadAgentTimeline(id) {
        const response = await fetch(`/api/simulation/${id}/agents/timeline`);
        return await response.json();
    },

    async loadAgentSummary(id) {
        const response = await fetch(`/api/simulation/${id}/agents/summary`);
        return await response.json();
    },

    async loadSimulationDetail(id) {
        const response = await fetch(`/api/simulation/${id}/detail`);
        return await response.json();
    },

    async deleteSimulation(id) {
        const response = await fetch(`/api/simulation/${id}/delete`, { method: 'POST' });
        return await response.json();
    }
};
