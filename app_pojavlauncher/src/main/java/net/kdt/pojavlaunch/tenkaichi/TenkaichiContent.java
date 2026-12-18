package net.kdt.pojavlaunch.tenkaichi;

public final class TenkaichiContent {
    public static final class NewsSlide {
        public final String badge;
        public final String title;
        public final String description;
        public final String date;

        public NewsSlide(String badge, String title, String description, String date) {
            this.badge = badge;
            this.title = title;
            this.description = description;
            this.date = date;
        }
    }

    public static final class ShortNewsItem {
        public final String date;
        public final String title;

        public ShortNewsItem(String date, String title) {
            this.date = date;
            this.title = title;
        }
    }

    public static final class RuleItem {
        public final String title;
        public final String desc;

        public RuleItem(String title, String desc) {
            this.title = title;
            this.desc = desc;
        }
    }

    public static final class SystemItem {
        public final String name;
        public final String tag;
        public final String desc;

        public SystemItem(String name, String tag, String desc) {
            this.name = name;
            this.tag = tag;
            this.desc = desc;
        }
    }

    public static final NewsSlide[] HERO_NEWS_SLIDES = new NewsSlide[]{
            new NewsSlide(
                    "ATUALIZAÇÃO",
                    "Nova Temporada - O Despertar do Guerreiro!",
                    "A nova temporada já está no ar! Novos sistemas, missões, transformações, Sala do Tempo e auto-login integrado pelo Tenkaichi Launcher.",
                    "25 de Novembro de 2026"
            ),
            new NewsSlide(
                    "NOVIDADE",
                    "Login Instantâneo pelo Launcher Oficial!",
                    "Entre com sua conta Original (Microsoft) ou Pirata direto no Tenkaichi Launcher e pule a tela de login dentro do jogo automaticamente.",
                    "23 de Novembro de 2026"
            ),
            new NewsSlide(
                    "BALANCEAMENTO",
                    "Impact Combat & Passivas Exclusivas Tenkaichi",
                    "Novas animações de combate, efeitos de aura, sistema de Clãs e otimizações de performance para Forge 1.20.1.",
                    "20 de Novembro de 2026"
            ),
            new NewsSlide(
                    "EVENTO",
                    "Torneio de Artes Marciais & Bosses Dimensionais",
                    "Participe dos eventos de fim de semana, conquiste Fragmentos e Orbs exclusivos e suba no ranking do servidor.",
                    "18 de Novembro de 2026"
            )
    };

    public static final ShortNewsItem[] LATEST_NEWS_LIST = new ShortNewsItem[]{
            new ShortNewsItem("25/11", "Tenkaichi Launcher v1.0 disponível!"),
            new ShortNewsItem("23/11", "Evento de Fim de Semana!"),
            new ShortNewsItem("21/11", "Correções de bugs e melhorias."),
            new ShortNewsItem("18/11", "Sistema de Rank atualizado."),
            new ShortNewsItem("15/11", "Novos itens na loja.")
    };

    public static final RuleItem[] SERVER_RULES = new RuleItem[]{
            new RuleItem(
                    "1. Respeito e Conduta",
                    "Mantenha o respeito com todos os jogadores e membros da equipe. Racismo, assédio ou toxicidade grave resultam em banimento imediato."
            ),
            new RuleItem(
                    "2. Proibido Uso de Trapaças / Macros",
                    "Mods de vantagem injusta (X-Ray, KillAura, AutoClicker, SpeedHack) são estritamente proibidos. Use apenas o modpack oficial."
            ),
            new RuleItem(
                    "3. Abuso de Bugs e Exploits",
                    "Ao encontrar qualquer falha no mod ou servidor, reporte imediatamente no Discord da equipe. Explorar bugs resulta em punição e reset."
            ),
            new RuleItem(
                    "4. Segurança da Conta",
                    "Nunca compartilhe sua senha ou sessão. Contas Original e Pirata possuem proteção anti-roubo integrada no TenkaichiAuth."
            ),
            new RuleItem(
                    "5. Comércio e Trocas",
                    "Negociações dentro do servidor são de responsabilidade dos jogadores. Golpes comprovados são passíveis de punição."
            )
    };

    public static final SystemItem[] GAME_SYSTEMS = new SystemItem[]{
            new SystemItem(
                    "Sala do Tempo (Solo & Grupo)",
                    "PvE / Treino",
                    "Desafios progressivos com fases cronometradas, multiplicadores de treino e recompensas especiais."
            ),
            new SystemItem(
                    "Passivas Raciais & Zenkai",
                    "Combate",
                    "Evolua através de batalhas intensas com passivas como Vampiric Strike, Battle Fury, Iron Skin e Zenkai."
            ),
            new SystemItem(
                    "Sistema de Clãs Tenkaichi",
                    "Social",
                    "Crie seu clã, personalize tags exclusivas e dispute território e rankings sazonais."
            ),
            new SystemItem(
                    "Auto-Login Tenkaichi Bridge",
                    "Segurança",
                    "Quem entra pelo Tenkaichi Launcher autentica automaticamente no servidor sem precisar digitar /login."
            )
    };

    private TenkaichiContent() {}
}
