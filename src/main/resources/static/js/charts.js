const Charts = {
    mainChart: null,
    ganttChart: null,
    _chartData: [],

    init() {
        this.mainChart = echarts.init(document.getElementById('mainChart'));
        this.ganttChart = echarts.init(document.getElementById('ganttChart'));
        // 注册 dataZoom 事件，缩放后动态调整 markLine
        this.mainChart.on('dataZoom', () => this._updateMainMarkLine());
        this.ganttChart.on('dataZoom', () => this._updateGanttMarkLine());
        window.addEventListener('resize', () => {
            this.mainChart && this.mainChart.resize();
            this.ganttChart && this.ganttChart.resize();
        });
    },

    _parseTimeMs(value) {
        if (!value) return null;
        if (Array.isArray(value) && value.length >= 6) {
            return new Date(value[0], value[1] - 1, value[2], value[3], value[4], value[5]).getTime();
        }
        const t = new Date(value).getTime();
        return isNaN(t) ? null : t;
    },

    _buildWindowMarkLines(chartData, visibleMin, visibleMax) {
        const SEGMENTS = 10;
        if (!chartData || chartData.length === 0 || visibleMin >= visibleMax) return [];
        // 提取落在可见范围内的真实窗口边界（simulatedTime）
        const boundaries = [];
        for (const d of chartData) {
            const t = this._parseTimeMs(d.simulatedTime);
            if (t !== null && t >= visibleMin && t <= visibleMax) {
                boundaries.push(t);
            }
        }
        if (boundaries.length === 0) return [];
        // 若可见边界数 ≤ 11，全部展示
        if (boundaries.length <= SEGMENTS + 1) {
            return boundaries.map(t => ({ xAxis: t }));
        }
        // 固定 10 等分：从 boundaries 中均匀选取 11 个点
        const lines = [];
        const n = boundaries.length;
        for (let i = 0; i <= SEGMENTS; i++) {
            const idx = Math.round(i * (n - 1) / SEGMENTS);
            lines.push({ xAxis: boundaries[idx] });
        }
        return lines;
    },

    _getMinValueSpan(chartData) {
        if (!chartData || chartData.length < 2) return 0;
        const t0 = this._parseTimeMs(chartData[0].simulatedTime);
        const t1 = this._parseTimeMs(chartData[1].simulatedTime);
        if (t0 === null || t1 === null) return 0;
        const period = t1 - t0;
        return period > 0 ? period * 10 : 0;
    },

    _updateMainMarkLine() {
        if (!this.mainChart || this._chartData.length === 0) return;
        const option = this.mainChart.getOption();
        const dz = option.dataZoom && option.dataZoom[0];
        const timestamps = this._chartData.map(d => this._parseTimeMs(d.simulatedTime)).filter(t => t !== null);
        if (timestamps.length === 0) return;
        const minTime = Math.min(...timestamps);
        const maxTime = Math.max(...timestamps);
        const visibleMin = (dz && dz.startValue != null) ? dz.startValue : minTime;
        const visibleMax = (dz && dz.endValue != null) ? dz.endValue : maxTime;
        const markLines = this._buildWindowMarkLines(this._chartData, visibleMin, visibleMax);
        this.mainChart.setOption({
            series: [{ markLine: { data: markLines } }]
        });
    },

    _updateGanttMarkLine() {
        if (!this.ganttChart || this._chartData.length === 0) return;
        const option = this.ganttChart.getOption();
        const dz = option.dataZoom && option.dataZoom[0];
        const timestamps = this._chartData.map(d => this._parseTimeMs(d.simulatedTime)).filter(t => t !== null);
        if (timestamps.length === 0) return;
        const minTime = Math.min(...timestamps);
        const maxTime = Math.max(...timestamps);
        const visibleMin = (dz && dz.startValue != null) ? dz.startValue : minTime;
        const visibleMax = (dz && dz.endValue != null) ? dz.endValue : maxTime;
        const markLines = this._buildWindowMarkLines(this._chartData, visibleMin, visibleMax);
        this.ganttChart.setOption({
            series: [{}, { markLine: { data: markLines } }]
        });
    },

    renderMain(chartData) {
        if (!this.mainChart || chartData.length === 0) return;
        this._chartData = chartData;

        // 将 simulatedTime 转为时间戳，series 使用 [timestamp, value] 格式
        const series = [
            { name: '目标并发', data: chartData.map(d => [this._parseTimeMs(d.simulatedTime), d.concurrency]) },
            { name: '振铃中', data: chartData.map(d => [this._parseTimeMs(d.simulatedTime), d.states.ringing]) },
            { name: '机器人中', data: chartData.map(d => [this._parseTimeMs(d.simulatedTime), d.states.robot]) },
            { name: '排队中', data: chartData.map(d => [this._parseTimeMs(d.simulatedTime), d.states.queuing]) },
            { name: '通话中', data: chartData.map(d => [this._parseTimeMs(d.simulatedTime), d.states.talking]) },
            { name: '空闲坐席', data: chartData.map(d => [this._parseTimeMs(d.simulatedTime), d.agents.free]) }
        ];

        // 初始 markLine 从真实窗口边界中固定10等分选取
        const timestamps = chartData.map(d => this._parseTimeMs(d.simulatedTime)).filter(t => t !== null);
        const minTime = Math.min(...timestamps);
        const maxTime = Math.max(...timestamps);
        const markLines = this._buildWindowMarkLines(chartData, minTime, maxTime);
        const minValueSpan = this._getMinValueSpan(chartData);

        const option = {
            tooltip: {
                trigger: 'axis',
                axisPointer: { type: 'cross' },
                formatter: function(params) {
                    let result = '';
                    for (const p of params) {
                        const date = new Date(p.value[0]);
                        const time = String(date.getHours()).padStart(2, '0') + ':' +
                                     String(date.getMinutes()).padStart(2, '0') + ':' +
                                     String(date.getSeconds()).padStart(2, '0');
                        result += `${time}<br/>${p.marker}${p.seriesName}: ${p.value[1]}<br/>`;
                    }
                    return result;
                }
            },
            legend: { data: series.map(s => s.name), top: 0 },
            grid: { left: '3%', right: '4%', bottom: '15%', top: '12%', containLabel: true },
            dataZoom: [
                { type: 'slider', show: true, xAxisIndex: [0], start: 0, end: 100, bottom: 5, height: 40, minValueSpan: minValueSpan, handleSize: '100%', handleStyle: { color: '#fff', borderColor: '#999', borderWidth: 1, shadowBlur: 2, shadowColor: 'rgba(0,0,0,0.3)', shadowOffsetX: 1, shadowOffsetY: 1 }, backgroundColor: 'rgba(240,240,240,0.5)', fillerColor: 'rgba(64,158,255,0.15)', borderColor: '#ddd' },
                { type: 'inside', xAxisIndex: [0], start: 0, end: 100, minValueSpan: minValueSpan }
            ],
            xAxis: {
                type: 'time',
                name: '模拟时间',
                axisLabel: { show: false },
                splitLine: { show: false }  // 去掉背景竖实线，完全用 markLine 虚线表示刻度
            },
            yAxis: { type: 'value', name: '数量', minInterval: 1 },
            series: series.map((s, idx) => ({
                name: s.name,
                type: 'line',
                data: s.data,
                smooth: true,
                symbol: 'none',
                lineStyle: { width: 2 },
                areaStyle: idx === 0 ? { opacity: 0.1 } : undefined,
                markLine: idx === 0 ? {
                    symbol: 'none',
                    silent: true,
                    lineStyle: { type: 'dashed', color: '#d0d0d0', width: 1 },
                    label: {
                        show: true,
                        position: 'start',
                        formatter: function(params) {
                            const date = new Date(params.value);
                            const h = String(date.getHours()).padStart(2, '0');
                            const m = String(date.getMinutes()).padStart(2, '0');
                            const s = String(date.getSeconds()).padStart(2, '0');
                            return h + ':' + m + ':' + s;
                        },
                        fontSize: 10,
                        color: '#888'
                    },
                    data: markLines
                } : undefined
            }))
        };

        this.mainChart.setOption(option, true);
        this._updateMainMarkLine();
    },

    renderGantt(agentTimelineData, chartData) {
        if (!this.ganttChart) return;

        const agentIds = [...new Set(agentTimelineData.map(d => d.agentId))].sort((a, b) => a - b);

        const allBusy = agentTimelineData.filter(d => d.state === 1 && d.startTime);
        const busyRecords = allBusy.filter(d => d.endTime);
        const incomplete = allBusy.length - busyRecords.length;
        if (incomplete > 0) {
            console.warn(`[甘特图] 过滤掉 ${incomplete} 条未完成的坐席记录（正在通话中），模拟结束后刷新可查看完整图`);
        }

        if (busyRecords.length === 0) {
            this.ganttChart.setOption({
                title: { text: '暂无坐席时间线数据', left: 'center', top: 'center', textStyle: { color: '#999' } },
                xAxis: { type: 'time' },
                yAxis: { type: 'category', data: [] },
                series: []
            }, true);
            return;
        }

        this._chartData = chartData;

        // 初始 markLine 从真实窗口边界中固定10等分选取
        let markLines = [];
        if (chartData.length >= 2) {
            const timestamps = chartData.map(d => this._parseTimeMs(d.simulatedTime)).filter(t => t !== null);
            if (timestamps.length >= 2) {
                const minTime = Math.min(...timestamps);
                const maxTime = Math.max(...timestamps);
                markLines = this._buildWindowMarkLines(chartData, minTime, maxTime);
            }
        }
        const minValueSpan = this._getMinValueSpan(chartData);

        const option = {
            title: { text: '' },
            tooltip: {
                formatter: function(params) {
                    if (params.seriesType === 'markLine') return '';
                    const d = params.data;
                    return `坐席 ${d.agentId}<br/>开始: ${d.startTime}<br/>结束: ${d.endTime}<br/>客户索引: ${d.customerBatchIndex !== null ? d.customerBatchIndex : '-'}`;
                }
            },
            grid: { left: '8%', right: '4%', top: '5%', bottom: '15%', containLabel: true },
            dataZoom: [
                { type: 'slider', show: true, xAxisIndex: [0], start: 0, end: 100, bottom: 5, height: 40, minValueSpan: minValueSpan, handleSize: '100%', handleStyle: { color: '#fff', borderColor: '#999', borderWidth: 1, shadowBlur: 2, shadowColor: 'rgba(0,0,0,0.3)', shadowOffsetX: 1, shadowOffsetY: 1 }, backgroundColor: 'rgba(240,240,240,0.5)', fillerColor: 'rgba(64,158,255,0.15)', borderColor: '#ddd' },
                { type: 'inside', xAxisIndex: [0], start: 0, end: 100, minValueSpan: minValueSpan }
            ],
            xAxis: {
                type: 'time',
                name: '模拟时间',
                axisLabel: { show: false },
                splitLine: { show: false }  // 去掉背景竖实线，完全用 markLine 虚线表示刻度
            },
            yAxis: {
                type: 'category',
                data: agentIds.map(id => '坐席 ' + id),
                inverse: true,
                splitLine: { show: true, lineStyle: { color: '#f5f5f5' } }
            },
            series: [
                {
                    type: 'custom',
                    renderItem: function(params, api) {
                        const categoryIndex = api.value(0);
                        const start = api.coord([api.value(1), categoryIndex]);
                        const end = api.coord([api.value(2), categoryIndex]);
                        const height = api.size([0, 1])[1] * 0.6;
                        const rectShape = echarts.graphic.clipRectByRect({
                            x: start[0], y: start[1] - height / 2,
                            width: end[0] - start[0], height: height
                        }, {
                            x: params.coordSys.x, y: params.coordSys.y,
                            width: params.coordSys.width, height: params.coordSys.height
                        });
                        return rectShape && {
                            type: 'rect',
                            shape: rectShape,
                            style: api.style({ fill: '#ff4d4f' })
                        };
                    },
                    encode: { x: [1, 2], y: 0 },
                    data: busyRecords.map(d => {
                        const startMs = this._parseTimeMs(d.startTime);
                        const endMs = this._parseTimeMs(d.endTime);
                        return {
                            value: [
                                agentIds.indexOf(d.agentId),
                                startMs,
                                endMs,
                                d.agentId
                            ],
                            agentId: d.agentId,
                            startTime: d.startTime,
                            endTime: d.endTime,
                            customerBatchIndex: d.customerBatchIndex
                        };
                    }).filter(d => d.value[1] !== null && d.value[2] !== null && d.value[2] >= d.value[1])
                },
                {
                    type: 'scatter',
                    symbol: 'none',
                    markLine: {
                        symbol: 'none',
                        silent: true,
                        lineStyle: { type: 'dashed', color: '#d0d0d0', width: 1 },
                        label: {
                            show: true,
                            position: 'end',
                            formatter: function(params) {
                                const date = new Date(params.value);
                                const h = String(date.getHours()).padStart(2, '0');
                                const m = String(date.getMinutes()).padStart(2, '0');
                                const s = String(date.getSeconds()).padStart(2, '0');
                                return h + ':' + m + ':' + s;
                            },
                            fontSize: 10,
                            color: '#888'
                        },
                        data: markLines
                    },
                    data: []
                }
            ]
        };

        this.ganttChart.setOption(option, true);
        this._updateGanttMarkLine();
    }
};
