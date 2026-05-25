// ==================== 全局状态 ====================
let currentSimulationId = null;
let isRunning = false;
let chartData = [];
let agentTimelineData = [];

// ==================== 启动模拟 ====================
async function adjustConcurrency() {
    if (isRunning) return;
    const btn = document.getElementById("runBtn");
    btn.disabled = true;
    isRunning = true;
    clearOutput();
    chartData = [];
    agentTimelineData = [];
    currentSimulationId = null;
    switchTab('chart');
    resetAllPanels(true);

    const requestData = {
        minConcurrency: parseInt(document.getElementById("cfgMinConcurrency").value),
        maxConcurrencyCap: parseInt(document.getElementById("cfgMaxConcurrencyCap").value),
        initConcurrency: parseInt(document.getElementById("cfgInitConcurrency").value),
        controlPeriodSec: parseInt(document.getElementById("cfgControlPeriodSec").value),
        statWindowSec: parseInt(document.getElementById("cfgStatWindowSec").value),
        agents: parseInt(document.getElementById("cfgAgents").value),
        reserveAgents: parseInt(document.getElementById("cfgReserveAgents").value),
        alpha: parseFloat(document.getElementById("cfgAlpha").value),
        k: parseFloat(document.getElementById("cfgK").value),
        rounds: parseInt(document.getElementById("rounds").value),
        batchId: parseInt(document.getElementById("batchId").value)
    };

    try {
        const response = await API.startSimulation(requestData);

        // 后端已同步创建 simulation 记录，立即刷新列表显示"运行中"
        loadSimulationList();

        if (!response.ok) {
            const err = await response.text();
            throw new Error("HTTP " + response.status + ": " + err);
        }

        const reader = response.body.getReader();
        const decoder = new TextDecoder();
        let buffer = "";
        let resultArr = [];
        let paramsLoaded = false;

        while (true) {
            const { done, value } = await reader.read();
            if (done) break;
            buffer += decoder.decode(value, { stream: true });

            let boundary = buffer.indexOf("\n\n");
            while (boundary !== -1) {
                const event = buffer.substring(0, boundary);
                buffer = buffer.substring(boundary + 2);

                for (const line of event.split("\n")) {
                    if (line.startsWith("data:")) {
                        const dataStr = line.substring(5).trim();
                        if (!dataStr) continue;
                        try {
                            const obj = JSON.parse(dataStr);
                            if (obj.done) {
                                document.getElementById("resultOutput").innerText =
                                    "模拟完成! simulationId=" + obj.simulationId + "\n最终结果: [" + obj.result.join(", ") + "]";
                                isRunning = false;
                                btn.disabled = false;
                                loadSimulationList();
                                // 加载坐席时间线、汇总、参数
                                if (obj.simulationId) {
                                    currentSimulationId = obj.simulationId;
                                    loadAgentTimeline(obj.simulationId);
                                    loadAgentSummary(obj.simulationId);
                                    loadSimulationDetail(obj.simulationId);
                                }
                            } else {
                                currentSimulationId = obj.simulationId;
                                resultArr.push(obj.concurrency);
                                document.getElementById("resultOutput").innerText =
                                    "实时结果: [" + resultArr.join(", ") + "]";
                                const logsEl = document.getElementById("logsOutput");
                                logsEl.textContent += obj.log + "\n\n";
                                logsEl.scrollTop = logsEl.scrollHeight;

                                // 第一轮到达时立即加载完整参数（含批次范围）
                                if (!paramsLoaded && obj.simulationId) {
                                    paramsLoaded = true;
                                    loadSimulationDetail(obj.simulationId);
                                }

                                // 收集图表数据
                                if (obj.simulatedTime) {
                                    chartData.push({
                                        round: obj.round,
                                        simulatedTime: obj.simulatedTime,
                                        concurrency: obj.concurrency,
                                        states: obj.states,
                                        agents: obj.agents,
                                        window: obj.window
                                    });
                                    Charts.renderMain(chartData);
                                }
                            }
                        } catch (e) {
                            console.error("SSE parse error", e);
                        }
                    }
                }
                boundary = buffer.indexOf("\n\n");
            }
        }
    } catch (e) {
        document.getElementById("resultOutput").innerText = "Error: " + e.message;
        isRunning = false;
        btn.disabled = false;
    }
}

// ==================== 模拟参数 ====================
async function loadSimulationDetail(id) {
    try {
        const result = await API.loadSimulationDetail(id);
        // 防止竞态：如果用户已切换其他模拟，丢弃旧结果
        if (id !== currentSimulationId) return;
        if (result.code === 200 && result.data) {
            renderSimulationDetail(result.data);
        }
    } catch (e) {
        console.error("加载模拟参数失败", e);
    }
}

function renderSimulationDetail(data) {
    const container = document.getElementById('paramsContainer');
    if (!data) {
        container.innerHTML = '<div style="color:#999;padding:40px;text-align:center">暂无参数数据</div>';
        return;
    }

    let html = '<div style="display:flex;gap:20px;flex-wrap:wrap">';

    // 任务参数
    html += '<div style="flex:1;min-width:280px">';
    html += '<h3 style="margin-bottom:10px">任务参数</h3>';
    html += '<table style="width:100%;border-collapse:collapse;font-size:13px">';
    html += '<tr style="background:#f0f0f0"><th style="padding:8px;text-align:left;width:50%">参数</th><th style="padding:8px;text-align:left">值</th></tr>';
    const taskParams = [
        ['最小并发数', data.minConcurrency],
        ['最大并发数', data.maxConcurrencyCap],
        ['初始并发数', data.initConcurrency],
        ['控制周期(秒)', data.controlPeriodSec],
        ['统计窗口(秒)', data.statWindowSec],
        ['坐席数量', data.agents],
        ['预留坐席', data.reserveAgents],
        ['外呼比例 α', data.alpha],
        ['延迟系数 K', data.k],
        ['执行轮次', data.rounds],
        ['批次ID', data.batchId]
    ];
    for (const [label, value] of taskParams) {
        html += `<tr style="border-bottom:1px solid #f0f0f0"><td style="padding:8px;color:#666">${label}</td><td style="padding:8px;font-weight:500">${value !== null ? value : '-'}</td></tr>`;
    }
    html += '</table></div>';

    // 批次参数
    if (data.batch) {
        html += '<div style="flex:1;min-width:280px">';
        html += '<h3 style="margin-bottom:10px">批次参数</h3>';
        html += '<table style="width:100%;border-collapse:collapse;font-size:13px">';
        html += '<tr style="background:#f0f0f0"><th style="padding:8px;text-align:left;width:50%">参数</th><th style="padding:8px;text-align:left">值</th></tr>';
        html += `<tr style="border-bottom:1px solid #f0f0f0"><td style="padding:8px;color:#666">批次名称</td><td style="padding:8px;font-weight:500">${data.batch.batchName || '-'}</td></tr>`;
        html += `<tr style="border-bottom:1px solid #f0f0f0"><td style="padding:8px;color:#666">客户数量</td><td style="padding:8px;font-weight:500">${data.batch.count !== null ? data.batch.count : '-'}</td></tr>`;
        html += `<tr style="border-bottom:1px solid #f0f0f0"><td style="padding:8px;color:#666">振铃挂断</td><td style="padding:8px;font-weight:500">${data.batch.ringHangupCount !== null ? data.batch.ringHangupCount : '-'}</td></tr>`;
        html += `<tr style="border-bottom:1px solid #f0f0f0"><td style="padding:8px;color:#666">机器人挂断</td><td style="padding:8px;font-weight:500">${data.batch.robotHangupCount !== null ? data.batch.robotHangupCount : '-'}</td></tr>`;
        html += `<tr style="border-bottom:1px solid #f0f0f0"><td style="padding:8px;color:#666">人工通话挂断</td><td style="padding:8px;font-weight:500">${data.batch.talkHangupCount !== null ? data.batch.talkHangupCount : '-'}</td></tr>`;

        const rangeRows = [
            ['接通率范围', data.batch.connectRateMin, data.batch.connectRateMax],
            ['转人工率范围', data.batch.transferRateMin, data.batch.transferRateMax],
            ['振铃时间(s)', data.batch.ringTimeMin, data.batch.ringTimeMax],
            ['机器人时间(s)', data.batch.robotTimeMin, data.batch.robotTimeMax],
            ['排队时间(s)', data.batch.queueTimeMin, data.batch.queueTimeMax],
            ['通话时间(s)', data.batch.talkTimeMin, data.batch.talkTimeMax]
        ];
        for (const [label, min, max] of rangeRows) {
            const minStr = min !== null ? min : '-';
            const maxStr = max !== null ? max : '-';
            html += `<tr style="border-bottom:1px solid #f0f0f0"><td style="padding:8px;color:#666">${label}</td><td style="padding:8px;font-weight:500">${minStr} ~ ${maxStr}</td></tr>`;
        }
        html += '</table></div>';
    }

    html += '</div>';
    container.innerHTML = html;
}

// ==================== 汇总统计 ====================
function renderSummary(summary) {
    const container = document.getElementById('summaryContainer');
    if (!summary) {
        container.innerHTML = '<div style="color:#999;padding:20px;text-align:center">暂无数据</div>';
        return;
    }
    const fmt = (v) => v !== undefined && v !== null ? parseFloat(v).toFixed(2) : '0.00';
    // 优先使用后端已格式化的时间字符串，无则 fallback 到秒数
    const fmtTime = (timeVal, secVal) => {
        if (timeVal !== undefined && timeVal !== null) return timeVal;
        return fmt(secVal) + 's';
    };
    const busyRate = fmt(summary.busyRate);

    let html = '<div class="summary-cards">';
    html += `<div class="summary-card"><div class="value">${fmtTime(summary.maxFreeTime, summary.maxFreeSec)}</div><div class="label">最长空闲时间</div></div>`;
    html += `<div class="summary-card"><div class="value">${fmtTime(summary.totalFreeTime, summary.totalFreeSec)}</div><div class="label">总空闲时间</div></div>`;
    html += `<div class="summary-card"><div class="value">${fmtTime(summary.avgFreeTime, summary.avgFreeSec)}</div><div class="label">平均空闲时间</div></div>`;
    html += `<div class="summary-card"><div class="value">${fmtTime(summary.avgFreeTimeByAgent, summary.avgFreeSecByAgent)}</div><div class="label">平均空闲时间(按坐席)</div></div>`;
    html += `<div class="summary-card"><div class="value">${fmtTime(summary.maxBusyTime, summary.maxBusySec)}</div><div class="label">最长忙线时间</div></div>`;
    html += `<div class="summary-card"><div class="value">${fmtTime(summary.totalBusyTime, summary.totalBusySec)}</div><div class="label">总忙线时间</div></div>`;
    html += `<div class="summary-card"><div class="value">${fmtTime(summary.avgBusyTime, summary.avgBusySec)}</div><div class="label">平均忙线时间</div></div>`;
    html += `<div class="summary-card"><div class="value">${fmtTime(summary.avgBusyTimeByAgent, summary.avgBusySecByAgent)}</div><div class="label">平均忙线时间(按坐席)</div></div>`;
    html += `<div class="summary-card"><div class="value">${busyRate}%</div><div class="label">忙线率</div></div>`;
    html += '</div>';

    if (summary.agents && summary.agents.length > 0) {
        html += '<h3 style="margin-top:16px">各坐席统计</h3>';
        html += '<div style="overflow-x:auto"><table style="width:100%;border-collapse:collapse;font-size:13px;min-width:800px">';
        html += '<tr style="background:#f0f0f0">';
        html += '<th style="padding:8px;text-align:left">坐席编号</th>';
        html += '<th style="padding:8px;text-align:right">总忙线</th>';
        html += '<th style="padding:8px;text-align:right">最长忙线</th>';
        html += '<th style="padding:8px;text-align:right">平均忙线</th>';
        html += '<th style="padding:8px;text-align:right">总空闲</th>';
        html += '<th style="padding:8px;text-align:right">最长空闲</th>';
        html += '<th style="padding:8px;text-align:right">平均空闲</th>';
        html += '<th style="padding:8px;text-align:right">忙线率</th>';
        html += '<th style="padding:8px;text-align:right">服务客户数</th>';
        html += '<th style="padding:8px;text-align:right">首次响应等待</th>';
        html += '<th style="padding:8px;text-align:right">最大连续空闲</th>';
        html += '<th style="padding:8px;text-align:right">转人工成功率</th>';
        html += '</tr>';
        for (const agent of summary.agents) {
            html += `<tr style="border-bottom:1px solid #f0f0f0">`;
            html += `<td style="padding:8px">坐席 ${agent.agentId}</td>`;
            html += `<td style="padding:8px;text-align:right">${fmtTime(agent.totalBusyTime, agent.totalBusySec)}</td>`;
            html += `<td style="padding:8px;text-align:right">${fmtTime(agent.maxBusyTime, agent.maxBusySec)}</td>`;
            html += `<td style="padding:8px;text-align:right">${fmtTime(agent.avgBusyTime, agent.avgBusySec)}</td>`;
            html += `<td style="padding:8px;text-align:right">${fmtTime(agent.totalFreeTime, agent.totalFreeSec)}</td>`;
            html += `<td style="padding:8px;text-align:right">${fmtTime(agent.maxFreeTime, agent.maxFreeSec)}</td>`;
            html += `<td style="padding:8px;text-align:right">${fmtTime(agent.avgFreeTime, agent.avgFreeSec)}</td>`;
            html += `<td style="padding:8px;text-align:right">${fmt(agent.busyRate)}%</td>`;
            html += `<td style="padding:8px;text-align:right">${agent.callsHandled !== undefined && agent.callsHandled !== null ? agent.callsHandled : '-'}</td>`;
            html += `<td style="padding:8px;text-align:right">${fmtTime(agent.firstResponseTime, agent.firstResponseSec)}</td>`;
            html += `<td style="padding:8px;text-align:right">${fmtTime(agent.maxConsecutiveFreeTime, agent.maxConsecutiveFreeSec)}</td>`;
            html += `<td style="padding:8px;text-align:right">${fmt(agent.transferSuccessRate)}%</td>`;
            html += `</tr>`;
        }
        html += '</table></div>';
    }
    container.innerHTML = html;
}

// ==================== 模拟列表 ====================
async function loadSimulationList() {
    try {
        const result = await API.loadSimulationList();
        if (result.code === 200 && Array.isArray(result.data)) {
            renderSimulationList(result.data);
        }
    } catch (e) {
        console.error("加载模拟列表失败", e);
    }
}

function renderSimulationList(list) {
    const container = document.getElementById("simulationList");
    if (list.length === 0) {
        container.innerHTML = '<div style="padding:12px;color:#999;font-size:13px">暂无模拟记录</div>';
        return;
    }
    container.innerHTML = list.map(sim => {
        const statusClass = 'status-' + sim.status;
        const statusText = sim.status === 0 ? '运行中' : (sim.status === 1 ? '已完成' : '异常');
        const busyRate = sim.agentBusyRate ? (sim.agentBusyRate * 100).toFixed(1) + '%' : '-';
        const roundsStr = sim.status === 0 ? '-' : (sim.totalRounds || 0);
        return `<div class="sim-item ${sim.id === currentSimulationId ? 'active' : ''}" data-status="${sim.status}">
            <div onclick="viewSimulation(${sim.id})"><span class="sim-status ${statusClass}"></span><span class="sim-name">模拟 #${sim.id}</span></div>
            <div class="sim-meta" onclick="viewSimulation(${sim.id})">批次: ${sim.batchId} | ${statusText} | 轮次: ${roundsStr} | 繁忙率: ${busyRate}</div>
            <button class="sim-delete" title="删除" onclick="deleteSimulation(event, ${sim.id})">×</button>
        </div>`;
    }).join('');
}

// ==================== 统一重置所有面板 ====================
function resetAllPanels(loading) {
    const msg = loading ? '加载中...' : '请选择一个模拟记录查看数据';
    document.getElementById('resultOutput').innerText = msg;
    document.getElementById('logsOutput').innerText = msg;
    document.getElementById('summaryContainer').innerHTML = '<div style="color:#999;padding:40px;text-align:center">' + msg + '</div>';
    document.getElementById('paramsContainer').innerHTML = '<div style="color:#999;padding:40px;text-align:center">' + msg + '</div>';
    if (Charts.mainChart) {
        Charts.mainChart.clear();
        Charts.mainChart.setOption({
            title: { text: msg, left: 'center', top: 'center', textStyle: { color: '#999', fontSize: 14 } },
            grid: { left: '3%', right: '4%', bottom: '15%', top: '12%', containLabel: true },
            xAxis: { type: 'category', data: [], show: false },
            yAxis: { type: 'value', show: false },
            series: [],
            dataZoom: [{ show: false }, { show: false }],
            legend: { show: false }
        }, true);
    }
    if (Charts.ganttChart) {
        Charts.ganttChart.clear();
        Charts.ganttChart.setOption({
            title: { text: msg, left: 'center', top: 'center', textStyle: { color: '#999', fontSize: 14 } },
            grid: { left: '8%', right: '4%', top: '5%', bottom: '10%', containLabel: true },
            xAxis: { type: 'time', show: false },
            yAxis: { type: 'category', data: [], show: false },
            series: [],
            dataZoom: [{ show: false }, { show: false }]
        }, true);
    }
}

// ==================== 删除模拟 ====================
async function deleteSimulation(event, id) {
    event.stopPropagation();
    if (!confirm('确定要删除模拟 #' + id + ' 吗？\n删除后将不可恢复。')) return;
    try {
        const result = await API.deleteSimulation(id);
        if (result.code === 200) {
            // 如果删除的是当前查看的模拟，重置面板
            if (id === currentSimulationId) {
                currentSimulationId = null;
                chartData = [];
                agentTimelineData = [];
                resetAllPanels(false);
            }
            loadSimulationList();
        } else {
            alert('删除失败: ' + (result.message || '未知错误'));
        }
    } catch (e) {
        console.error('删除模拟失败', e);
        alert('删除失败: ' + e.message);
    }
}

// ==================== 查看历史模拟 ====================
async function viewSimulation(id) {
    currentSimulationId = id;
    switchTab('chart');
    document.querySelectorAll('.sim-item').forEach(el => el.classList.remove('active'));
    const targetEl = document.querySelector(`.sim-item:has(.sim-delete[onclick*="${id}"])`) || event.currentTarget;
    if (targetEl) targetEl.classList.add('active');

    // 获取模拟状态（0=运行中, 1=已完成, 2=异常）
    const simStatus = targetEl ? parseInt(targetEl.getAttribute('data-status') || '1') : 1;
    const isRunningSim = simStatus === 0;

    // 先加载参数（参数在模拟创建时已确定），不阻塞其他面板
    loadSimulationDetail(id);
    // 重置各面板为加载状态，避免显示旧模拟的缓存数据
    resetAllPanels(true);

    // 运行中模拟：汇总和甘特图直接显示提示，不请求后端
    if (isRunningSim) {
        document.getElementById('summaryContainer').innerHTML =
            '<div style="color:#faad14;padding:40px;text-align:center;font-size:14px">⏳ 模拟运行中，请稍后查看汇总统计</div>';
        agentTimelineData = [];
        Charts.ganttChart.setOption({
            title: { text: '⏳ 模拟运行中，请稍后查看', left: 'center', top: 'center', textStyle: { color: '#faad14', fontSize: 14 } },
            grid: { left: '8%', right: '4%', top: '5%', bottom: '10%', containLabel: true },
            xAxis: { type: 'time', show: false },
            yAxis: { type: 'category', data: [], show: false },
            series: [],
            dataZoom: [{ show: false }, { show: false }]
        }, true);
    }

    // 加载轮次数据
    try {
        const roundsResult = await API.loadRounds(id);
        if (roundsResult.code === 200 && Array.isArray(roundsResult.data)) {
            const rounds = roundsResult.data;
            chartData = rounds.map(r => ({
                round: r.roundIdx,
                simulatedTime: r.simulatedTime,
                concurrency: r.targetConcurrency,
                states: {
                    dialing: r.dialing,
                    ringing: r.ringing,
                    robot: r.robot,
                    queuing: r.queuing,
                    talking: r.talking
                },
                agents: {
                    free: r.freeAgents,
                    busy: r.busyAgents
                },
                window: {
                    ended: r.windowEnded,
                    connect: r.windowConnect,
                    transfer: r.windowTransfer,
                    success: r.windowSuccess,
                    avgRingTime: r.avgRingTime,
                    avgRobotTime: r.avgRobotTime
                }
            }));
            Charts.renderMain(chartData);

            // 展示历史并发结果和决策日志
            const resultArr = rounds.map(r => r.targetConcurrency);
            document.getElementById("resultOutput").innerText =
                "历史结果: [" + resultArr.join(", ") + "]";
            const logsEl = document.getElementById("logsOutput");
            let logsText = "";
            for (const r of rounds) {
                if (r.decisionLog) {
                    logsText += r.decisionLog + "\n\n";
                }
            }
            logsEl.textContent = logsText;
            logsEl.scrollTop = logsEl.scrollHeight;
        }
    } catch (e) {
        console.error("加载轮次数据失败", e);
    }

    // 已完成/异常模拟：加载坐席时间线和汇总
    if (!isRunningSim) {
        await loadAgentTimeline(id);
        await loadAgentSummary(id);
    }
}

async function loadAgentTimeline(id) {
    try {
        const result = await API.loadAgentTimeline(id);
        if (id !== currentSimulationId) return;
        if (result.code === 200 && Array.isArray(result.data)) {
            agentTimelineData = result.data;
            Charts.renderGantt(agentTimelineData, chartData);
        }
    } catch (e) {
        console.error("加载坐席时间线失败", e);
    }
}

async function loadAgentSummary(id) {
    try {
        const result = await API.loadAgentSummary(id);
        if (id !== currentSimulationId) return;
        if (result.code === 200) {
            renderSummary(result.data);
        }
    } catch (e) {
        console.error("加载汇总失败", e);
    }
}

// ==================== 标签页切换 ====================
function switchTab(tabName) {
    document.querySelectorAll('.tab').forEach(t => t.classList.remove('active'));
    document.querySelectorAll('.tab-content').forEach(c => c.classList.remove('active'));
    document.querySelector(`.tab[data-tab="${tabName}"]`).classList.add('active');
    document.getElementById(`tab-${tabName}`).classList.add('active');
    if (tabName === 'chart') Charts.mainChart && Charts.mainChart.resize();
    if (tabName === 'gantt') Charts.ganttChart && Charts.ganttChart.resize();
}

// ==================== 辅助函数 ====================
function clearOutput() {
    document.getElementById("resultOutput").innerText = "";
    document.getElementById("logsOutput").innerText = "";
}

let isLoadingBatches = false;
let lastLoadTime = 0;
let lastBatchList = [];

async function loadBatches() {
    if (isLoadingBatches) return;
    if (Date.now() - lastLoadTime < 500) return;

    isLoadingBatches = true;
    const select = document.getElementById("batchId");
    const previousValue = select.value;

    try {
        const result = await API.loadBatches();

        if (result.code === 200 && Array.isArray(result.data)) {
            const newList = result.data;
            const isSame = newList.length === lastBatchList.length &&
                newList.every((b, i) =>
                    b.batchId === lastBatchList[i]?.batchId &&
                    b.batchName === lastBatchList[i]?.batchName
                );

            if (!isSame || select.options.length <= 1) {
                lastBatchList = newList;

                if (newList.length === 0) {
                    select.innerHTML = '<option value="" disabled selected>暂无批次，请先生成</option>';
                } else {
                    select.innerHTML = '<option value="" disabled>请选择批次</option>';
                    newList.forEach(batch => {
                        const option = document.createElement("option");
                        option.value = batch.batchId;
                        option.textContent = batch.batchName + " (" + batch.batchId + ")";
                        select.appendChild(option);
                    });
                    if (previousValue) {
                        select.value = previousValue;
                    }
                    if (!select.value) {
                        select.querySelector('option[value=""]').selected = true;
                    }
                }
            }
        }
    } catch (e) {
        console.error("加载批次列表失败", e);
    } finally {
        isLoadingBatches = false;
        lastLoadTime = Date.now();
    }
}

async function generateBatch() {
    const btn = document.getElementById("genBatchBtn");
    btn.disabled = true;

    const requestData = {
        batchName: document.getElementById("batchName").value,
        count: parseInt(document.getElementById("batchCount").value),
        connectRoteMin: parseFloat(document.getElementById("connectRoteMin").value),
        connectRoteMax: parseFloat(document.getElementById("connectRoteMax").value),
        transferRoteMin: parseFloat(document.getElementById("transferRoteMin").value),
        transferRoteMax: parseFloat(document.getElementById("transferRoteMax").value),
        ringTimeMin: parseFloat(document.getElementById("ringTimeMin").value),
        ringTimeMax: parseFloat(document.getElementById("ringTimeMax").value),
        robotTimeMin: parseFloat(document.getElementById("robotTimeMin").value),
        robotTimeMax: parseFloat(document.getElementById("robotTimeMax").value),
        queueTimeMin: parseFloat(document.getElementById("queueTimeMin").value),
        queueTimeMax: parseFloat(document.getElementById("queueTimeMax").value),
        talkTimeMin: parseFloat(document.getElementById("talkTimeMin").value),
        talkTimeMax: parseFloat(document.getElementById("talkTimeMax").value)
    };

    try {
        const result = await API.generateBatch(requestData);
        const output = document.getElementById("resultOutput");
        let text = "";
        if (result.code === 200 && result.data) {
            text += "批次生成成功！\n";
            text += "批次ID: " + result.data.batchId + "\n";
            text += "批次名字: " + result.data.batchName + "\n";
            text += "总数量: " + result.data.count + "\n";
            text += "振铃挂断: " + result.data.ringHangupCount + "\n";
            text += "机器人挂断: " + result.data.robotHangupCount + "\n";
            text += "人工通话挂断: " + result.data.talkHangupCount + "\n";
            text += "\n提示：已自动刷新批次列表并选中新批次。\n";
            lastLoadTime = 0;
            await loadBatches();
            document.getElementById("batchId").value = result.data.batchId;
        } else {
            text += "Error [" + (result.code || "unknown") + "]: " + (result.message || "Unknown error");
        }
        output.innerText = text;
    } catch (e) {
        document.getElementById("resultOutput").innerText = "Error: " + e.message;
    } finally {
        btn.disabled = false;
    }
}

window.onload = function() {
    // 参数默认值
    document.getElementById("cfgMinConcurrency").value = 5;
    document.getElementById("cfgMaxConcurrencyCap").value = 300;
    document.getElementById("cfgInitConcurrency").value = 150;
    document.getElementById("cfgControlPeriodSec").value = 30;
    document.getElementById("cfgStatWindowSec").value = 180;
    document.getElementById("cfgAgents").value = 10;
    document.getElementById("cfgReserveAgents").value = 2;
    document.getElementById("cfgAlpha").value = 1.0;
    document.getElementById("cfgK").value = 0.7;
    document.getElementById("rounds").value = 400;

    document.getElementById("connectRoteMin").value = 0.3;
    document.getElementById("connectRoteMax").value = 0.5;
    document.getElementById("transferRoteMin").value = 0.1;
    document.getElementById("transferRoteMax").value = 0.2;
    document.getElementById("ringTimeMin").value = 10;
    document.getElementById("ringTimeMax").value = 50;
    document.getElementById("robotTimeMin").value = 20;
    document.getElementById("robotTimeMax").value = 100;
    document.getElementById("queueTimeMin").value = 5;
    document.getElementById("queueTimeMax").value = 15;
    document.getElementById("talkTimeMin").value = 40;
    document.getElementById("talkTimeMax").value = 120;

    document.getElementById("batchName").value = "测试批次";
    document.getElementById("batchCount").value = 100;
    document.getElementById("batchId").innerHTML = '<option value="" disabled selected>点击展开批次列表</option>';

    loadBatches();
    Charts.init();
    loadSimulationList();
    resetAllPanels(false);
};
