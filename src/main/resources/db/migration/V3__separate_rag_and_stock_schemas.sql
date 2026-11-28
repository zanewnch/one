CREATE SCHEMA IF NOT EXISTS rag;
CREATE SCHEMA IF NOT EXISTS stock;

ALTER TABLE public.dataset_metadata SET SCHEMA rag;
ALTER TABLE public.documents SET SCHEMA rag;
ALTER TABLE public.chunks SET SCHEMA rag;
ALTER TABLE public.questions SET SCHEMA rag;
ALTER TABLE public.answers SET SCHEMA rag;

ALTER TABLE public.stocks SET SCHEMA stock;
ALTER TABLE public.daily_prices SET SCHEMA stock;
ALTER TABLE public.trading_accounts SET SCHEMA stock;
ALTER TABLE public.trade_orders SET SCHEMA stock;
ALTER TABLE public.positions SET SCHEMA stock;
